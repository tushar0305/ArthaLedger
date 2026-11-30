package com.example

import com.example.data.model.AccountType
import com.example.data.model.BorrowerProfile
import com.example.data.model.CompoundingFrequency
import com.example.data.model.DateRangeFilter
import com.example.data.model.DateRangePreset
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.EmiPaymentType
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinancialAccount
import com.example.data.model.InterestType
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingRecord
import com.example.data.model.LendingStatus
import com.example.data.model.LoanCalcMethod
import com.example.data.model.LoanRecord
import com.example.data.model.RatePeriod
import com.example.data.model.RepaymentAllocationType
import com.example.data.model.RepaymentRecord
import com.example.data.model.WhatIfScenarioInput
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.domain.engine.LendingInterestEngine
import com.example.domain.engine.LoanEmiEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FinanceEngineUnitTest {

    private fun dateMillis(year: Int, month1Based: Int, day: Int): Long {
        return Calendar.getInstance(TimeZone.getDefault()).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `indian currency formatting handles lakhs crores decimals and negatives`() {
        assertEquals("₹1,00,000", IndianCurrencyFormatter.formatPaise(10_000_000L))
        assertEquals("₹1,25,450.50", IndianCurrencyFormatter.formatPaise(12_545_050L, showDecimals = true))
        assertEquals("₹1,00,00,000", IndianCurrencyFormatter.formatPaise(1_000_000_000L))
        assertEquals("-₹50,000", IndianCurrencyFormatter.formatPaise(-5_000_000L))
        assertEquals("₹1 L", IndianCurrencyFormatter.formatCompactPaise(10_000_000L))
        assertEquals("₹1.5 Cr", IndianCurrencyFormatter.formatCompactPaise(1_500_000_000L))
        assertEquals(12_545_050L, IndianCurrencyFormatter.parseRupeesToPaise("1,25,450.50"))
        assertEquals(200L, IndianCurrencyFormatter.parsePercentToBps("2"))
        assertEquals(1250L, IndianCurrencyFormatter.parsePercentToBps("12.5"))
    }

    @Test
    fun `rahul lending scenario simple interest 2 percent per month with partial repayment`() {
        val start = dateMillis(2025, 1, 1)
        val after2Months = FinanceDateUtils.addMonths(start, 2)
        val after4Months = FinanceDateUtils.addMonths(start, 4)

        val lending = LendingRecord(
            id = "lend_rahul",
            borrowerId = "b_rahul",
            borrowerName = "Rahul",
            principalPaise = 10_000_000L, // ₹1,00,000
            lendingDateMillis = start,
            interestApplicable = true,
            interestRateBps = 200L, // 2%
            ratePeriod = RatePeriod.MONTHLY.name,
            interestType = InterestType.SIMPLE.name,
            expectedRepaymentDateMillis = FinanceDateUtils.addMonths(start, 6)
        )

        // After 2 months: ₹1,00,000 * 2% * 2 = ₹4,000 interest (400,000 paise)
        val valAt2M = LendingInterestEngine.evaluateLending(lending, emptyList(), after2Months)
        assertEquals(10_000_000L, valAt2M.remainingPrincipalPaise)
        assertTrue("Expected ~₹4,000 accrued, got ${valAt2M.accruedInterestPaise}", valAt2M.accruedInterestPaise in 390_000L..410_000L)

        // Rahul pays ₹20,000 at month 2 (Interest first, then Principal)
        val (prinAlloc, intAlloc) = LendingInterestEngine.computeRepaymentAllocation(
            amountPaise = 2_000_000L,
            allocationType = RepaymentAllocationType.PRINCIPAL_AND_INTEREST,
            currentOutstandingPrincipalPaise = valAt2M.remainingPrincipalPaise,
            currentOutstandingInterestPaise = valAt2M.outstandingInterestPaise
        )
        assertEquals(valAt2M.outstandingInterestPaise, intAlloc)
        assertEquals(2_000_000L - intAlloc, prinAlloc)

        val repayment = RepaymentRecord(
            id = "rep_1",
            lendingId = lending.id,
            borrowerId = lending.borrowerId,
            borrowerName = "Rahul",
            amountPaise = 2_000_000L,
            principalAllocatedPaise = prinAlloc,
            interestAllocatedPaise = intAlloc,
            allocationType = RepaymentAllocationType.PRINCIPAL_AND_INTEREST.name,
            repaymentDateMillis = after2Months
        )

        // Evaluate 2 months later (month 4): interest accrues ONLY on reduced principal (~₹84,000 * 2% * 2 = ~₹3,360)
        val valAt4M = LendingInterestEngine.evaluateLending(lending, listOf(repayment), after4Months)
        assertEquals(10_000_000L - prinAlloc, valAt4M.remainingPrincipalPaise)
        assertEquals(intAlloc, valAt4M.interestReceivedPaise)
        assertTrue(
            "Subsequent 2 months interest on ~₹84k should be ~₹3,360, got ${valAt4M.outstandingInterestPaise}",
            valAt4M.outstandingInterestPaise in 320_000L..355_000L
        )
        assertEquals(LendingStatus.PARTIALLY_REPAID, valAt4M.computedStatus)
    }

    @Test
    fun `lending supports compound fixed monthly no interest term history and manual override`() {
        val start = dateMillis(2025, 1, 1)
        val mid = FinanceDateUtils.addMonths(start, 3)
        val end = FinanceDateUtils.addMonths(start, 6)

        // 1. Compound monthly at 2% per month on ₹1,00,000 for 6 months: 100000 * (1.02^6 - 1) ≈ ₹12,616
        val compound = LendingRecord(
            id = "c1",
            borrowerId = "b1",
            borrowerName = "Asha",
            principalPaise = 10_000_000L,
            lendingDateMillis = start,
            interestApplicable = true,
            interestRateBps = 200L,
            ratePeriod = RatePeriod.MONTHLY.name,
            interestType = InterestType.COMPOUND.name,
            compoundingFrequency = CompoundingFrequency.MONTHLY.name,
            expectedRepaymentDateMillis = end
        )
        val compVal = LendingInterestEngine.evaluateLending(compound, emptyList(), end)
        assertTrue("Compound interest should exceed simple ₹12,000, got ${compVal.accruedInterestPaise}", compVal.accruedInterestPaise > 1_220_000L)

        // 2. Fixed monthly ₹2,000/mo for 6 months = ₹12,000
        val fixedMonthly = compound.copy(
            id = "fm1",
            interestType = InterestType.FIXED_MONTHLY.name,
            fixedInterestPaise = 200_000L
        )
        val fmVal = LendingInterestEngine.evaluateLending(fixedMonthly, emptyList(), end)
        assertTrue("Fixed monthly 6m should be ~₹12,000, got ${fmVal.accruedInterestPaise}", fmVal.accruedInterestPaise in 1_180_000L..1_220_000L)

        // 3. No interest
        val noInterest = compound.copy(
            id = "ni1",
            interestApplicable = false,
            interestType = InterestType.NONE.name
        )
        val niVal = LendingInterestEngine.evaluateLending(noInterest, emptyList(), end)
        assertEquals(0L, niVal.accruedInterestPaise)
        assertEquals(10_000_000L, niVal.totalOutstandingPaise)

        // 4. Mid-way term change (2%/mo for first 3m = ₹6,000, then 1%/mo for next 3m = ₹3,000 => ~₹9,000 total)
        val changedTerms = compound.copy(
            id = "tc1",
            interestType = InterestType.SIMPLE.name,
            interestRateBps = 100L,
            termHistory = listOf(
                mapOf(
                    "effectiveFromMillis" to start,
                    "interestApplicable" to true,
                    "interestRateBps" to 200L,
                    "ratePeriod" to RatePeriod.MONTHLY.name,
                    "interestType" to InterestType.SIMPLE.name,
                    "fixedInterestPaise" to 0L,
                    "compoundingFrequency" to CompoundingFrequency.MONTHLY.name
                ),
                mapOf(
                    "effectiveFromMillis" to mid,
                    "interestApplicable" to true,
                    "interestRateBps" to 100L,
                    "ratePeriod" to RatePeriod.MONTHLY.name,
                    "interestType" to InterestType.SIMPLE.name,
                    "fixedInterestPaise" to 0L,
                    "compoundingFrequency" to CompoundingFrequency.MONTHLY.name
                )
            )
        )
        val tcVal = LendingInterestEngine.evaluateLending(changedTerms, emptyList(), end)
        assertTrue("Historical segment preserved: ~₹9,000 expected, got ${tcVal.accruedInterestPaise}", tcVal.accruedInterestPaise in 870_000L..930_000L)

        // 5. Manual status override
        val overridden = noInterest.copy(manualStatusOverride = LendingStatus.WRITTEN_OFF.name)
        val ovVal = LendingInterestEngine.evaluateLending(overridden, emptyList(), end)
        assertEquals(LendingStatus.WRITTEN_OFF, ovVal.computedStatus)
        assertTrue(ovVal.isManualOverride)
    }

    @Test
    fun `loan emi reducing balance 5 lakh at 12 percent for 36 months matches exact formula and amortizes to zero`() {
        val principalPaise = 50_000_000L // ₹5,00,000
        val emiPaise = LoanEmiEngine.calculateEmiPaise(
            principalPaise = principalPaise,
            annualRateBps = 1200L, // 12% p.a.
            tenureMonths = 36,
            method = LoanCalcMethod.REDUCING_BALANCE
        )
        // Exact EMI = ₹16,607.15 => 1,660,715 paise
        assertEquals(1_660_715L, emiPaise)

        val start = dateMillis(2025, 1, 5)
        val loan = LoanRecord(
            id = "loan_hdfc",
            loanName = "HDFC Personal Loan",
            lenderName = "HDFC Bank",
            originalPrincipalPaise = principalPaise,
            disbursementDateMillis = dateMillis(2024, 12, 5),
            interestRateBps = 1200L,
            calculationMethod = LoanCalcMethod.REDUCING_BALANCE.name,
            tenureMonths = 36L,
            emiAmountPaise = emiPaise,
            emiStartDateMillis = start,
            emiDueDay = 5L
        )

        val eval = LoanEmiEngine.evaluateLoan(loan, emptyList(), dateMillis(2025, 1, 1))
        assertEquals(36, eval.schedule.size)
        assertEquals(0L, eval.schedule.last().remainingPrincipalPaise)

        // Flat rate EMI check: ₹5,00,000 at 12% flat for 36m = total interest ₹1,80,000 -> total ₹6,80,000 / 36 = ₹18,888.89
        val flatEmi = LoanEmiEngine.calculateEmiPaise(principalPaise, 1200L, 36, LoanCalcMethod.FLAT_RATE)
        assertEquals(1_888_889L, flatEmi)

        // Extra principal prepayment of ₹1,00,000 saves substantial interest & reduces remaining balance
        val prepayment = EmiPaymentRecord(
            id = "pre_1",
            loanId = loan.id,
            loanName = loan.loanName,
            emiNumber = 0L,
            paymentType = EmiPaymentType.EXTRA_PRINCIPAL.name,
            paymentDateMillis = dateMillis(2025, 1, 10),
            amountPaidPaise = 10_000_000L,
            principalComponentPaise = 10_000_000L,
            interestComponentPaise = 0L
        )
        val afterPrepay = LoanEmiEngine.evaluateLoan(loan, listOf(prepayment), dateMillis(2025, 1, 15))
        assertEquals(40_000_000L, afterPrepay.principalOutstandingPaise)
        assertTrue(afterPrepay.remainingInterestEstimatePaise < eval.remainingInterestEstimatePaise)

        // Foreclosure brings principal outstanding to zero
        val foreclosure = EmiPaymentRecord(
            id = "fc_1",
            loanId = loan.id,
            loanName = loan.loanName,
            emiNumber = 0L,
            paymentType = EmiPaymentType.FORECLOSURE.name,
            paymentDateMillis = dateMillis(2025, 2, 1),
            amountPaidPaise = 40_000_000L,
            principalComponentPaise = 40_000_000L,
            interestComponentPaise = 0L
        )
        val foreclosedEval = LoanEmiEngine.evaluateLoan(loan, listOf(prepayment, foreclosure), dateMillis(2025, 2, 2))
        assertEquals(0L, foreclosedEval.principalOutstandingPaise)

        // Skipped EMI is marked SKIPPED in schedule
        val skipped = EmiPaymentRecord(
            id = "sk_1",
            loanId = loan.id,
            loanName = loan.loanName,
            emiNumber = 1L,
            paymentType = EmiPaymentType.SKIPPED.name,
            paymentDateMillis = start,
            amountPaidPaise = 0L,
            lateFeePaise = 50_000L
        )
        val skippedEval = LoanEmiEngine.evaluateLoan(loan, listOf(skipped), dateMillis(2025, 1, 10))
        assertEquals(EmiScheduleStatus.SKIPPED, skippedEval.schedule.first().status)
    }

    @Test
    fun `analytics net worth excludes internal transfers and emi principal from expenses and what-if is non mutating`() {
        val now = dateMillis(2025, 3, 15)
        val accounts = listOf(
            FinancialAccount(id = "a1", name = "HDFC", accountType = AccountType.SAVINGS.name, manualAsset = false, currentBalancePaise = 50_000_000L),
            FinancialAccount(id = "a2", name = "Gold", accountType = AccountType.GOLD.name, manualAsset = true, currentBalancePaise = 20_000_000L)
        )
        val borrower = BorrowerProfile(id = "b1", name = "Rahul")
        val lending = LendingRecord(
            id = "l1",
            borrowerId = "b1",
            borrowerName = "Rahul",
            principalPaise = 10_000_000L,
            lendingDateMillis = now,
            interestApplicable = false,
            interestType = InterestType.NONE.name,
            expectedRepaymentDateMillis = FinanceDateUtils.addMonths(now, 3)
        )
        val summaries = LendingInterestEngine.summarizeBorrowers(listOf(borrower), listOf(lending), emptyList(), now)

        val loan = LoanRecord(
            id = "ln1",
            loanName = "Car Loan",
            lenderName = "SBI",
            originalPrincipalPaise = 30_000_000L,
            disbursementDateMillis = now,
            interestRateBps = 1000L,
            tenureMonths = 24L,
            emiAmountPaise = LoanEmiEngine.calculateEmiPaise(30_000_000L, 1000L, 24),
            emiStartDateMillis = FinanceDateUtils.addMonths(now, 1)
        )
        val loanVal = LoanEmiEngine.evaluateLoan(loan, emptyList(), now)

        val ledger = listOf(
            LedgerTransaction(id = "tx1", txType = LedgerTxType.INCOME_RECEIVED.name, amountPaise = 15_000_000L, category = "Salary", dateMillis = now, recurring = true),
            LedgerTransaction(id = "tx2", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 4_000_000L, category = "Rent", dateMillis = now, recurring = true),
            LedgerTransaction(id = "tx3", txType = LedgerTxType.ACCOUNT_TRANSFER.name, amountPaise = 5_000_000L, category = "Transfer", dateMillis = now),
            LedgerTransaction(id = "tx4", txType = LedgerTxType.EMI_PAID.name, amountPaise = 1_384_348L, principalPortionPaise = 1_134_348L, interestPortionPaise = 250_000L, category = "Loan EMI", dateMillis = now)
        )
        val range = DateRangeFilter(DateRangePreset.THIS_MONTH, dateMillis(2025, 3, 1), dateMillis(2025, 3, 31))

        val metrics = FinancialAnalyticsEngine.computeDashboardMetrics(
            accounts = accounts,
            borrowerSummaries = summaries,
            loanValuations = listOf(loanVal),
            ledger = ledger,
            dateRange = range,
            nowMillis = now
        )

        // Assets = ₹5L liquid + ₹2L gold + ₹1L lending = ₹8L; Liabilities = ₹3L loan => Net Worth = ₹5L
        assertEquals(80_000_000L, metrics.totalAssetsPaise)
        assertEquals(30_000_000L, metrics.totalLiabilitiesPaise)
        assertEquals(50_000_000L, metrics.netWorthPaise)
        // Internal transfer excluded from income & expense; EMI principal NOT double-counted as expense (only interest cost counted)
        assertEquals(15_000_000L, metrics.periodIncomePaise)
        assertEquals(4_250_000L, metrics.periodExpensesPaise)

        // Forecast generates exact month counts
        val forecast12 = FinancialAnalyticsEngine.generateCashFlowForecast(
            monthsCount = 12,
            startingLiquidityPaise = metrics.totalLiquidityPaise,
            lendings = summaries.flatMap { it.lendings },
            loans = listOf(loanVal),
            ledger = ledger,
            reminders = emptyList(),
            nowMillis = now
        )
        assertEquals(12, forecast12.size)

        // What-if simulation: +20% salary raises 12M projected balance without mutating inputs
        val sim = FinancialAnalyticsEngine.runWhatIfSimulation(
            input = WhatIfScenarioInput(salaryChangePercent = 20f, horizonMonths = 12),
            startingLiquidityPaise = metrics.totalLiquidityPaise,
            lendings = summaries.flatMap { it.lendings },
            loans = listOf(loanVal),
            ledger = ledger,
            reminders = emptyList(),
            nowMillis = now
        )
        assertTrue("20% salary raise should create positive delta, got ${sim.balanceDeltaPaise}", sim.balanceDeltaPaise > 0L)
        assertEquals(30_000_000L, loanVal.principalOutstandingPaise) // Verified non-mutating
    }
}
