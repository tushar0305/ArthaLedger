package com.example

import com.example.data.model.AccountType
import com.example.data.model.ActivityEventCategory
import com.example.data.model.BorrowerProfile
import com.example.data.model.CategoryRule
import com.example.data.model.DateRangeFilter
import com.example.data.model.DateRangePreset
import com.example.data.model.DocumentType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialDocument
import com.example.data.model.FinancialGoal
import com.example.data.model.FinancialObligation
import com.example.data.model.GoalCategory
import com.example.data.model.InterestType
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingRecord
import com.example.data.model.ObligationCategory
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationStatus
import com.example.data.model.RatePeriod
import com.example.data.model.RepaymentRecord
import com.example.data.model.WhatIfScenarioInput
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.FinancialIntelligenceEngine
import com.example.domain.engine.LendingInterestEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class FinancialIntelligenceUnitTest {

    private fun dateMillis(year: Int, month1Based: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month1Based - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun leapYearAndDstSafeDaysBetween() {
        val feb1 = dateMillis(2024, 2, 1)
        val mar1 = dateMillis(2024, 3, 1)
        assertEquals(29L, FinanceDateUtils.daysBetween(feb1, mar1))

        val feb1NonLeap = dateMillis(2025, 2, 1)
        val mar1NonLeap = dateMillis(2025, 3, 1)
        assertEquals(28L, FinanceDateUtils.daysBetween(feb1NonLeap, mar1NonLeap))
    }

    @Test
    fun archivedAccountsExcludedFromLiquidityAndZeroSafeMetrics() {
        val accounts = listOf(
            FinancialAccount(id = "a1", name = "HDFC Savings", accountType = AccountType.SAVINGS.name, currentBalancePaise = 50_000_00L, archived = false),
            FinancialAccount(id = "a2", name = "Old Closed Bank", accountType = AccountType.SAVINGS.name, currentBalancePaise = 90_000_00L, archived = true)
        )
        val now = dateMillis(2026, 6, 15)
        val range = DateRangeFilter(DateRangePreset.THIS_MONTH, dateMillis(2026, 6, 1), dateMillis(2026, 6, 30))
        val metrics = FinancialAnalyticsEngine.computeDashboardMetrics(
            accounts = accounts,
            borrowerSummaries = emptyList(),
            loanValuations = emptyList(),
            ledger = emptyList(),
            dateRange = range,
            nowMillis = now
        )
        assertEquals(50_000_00L, metrics.totalLiquidityPaise)
        assertEquals(50_000_00L, metrics.netWorthPaise)
        assertEquals(0f, metrics.savingsRatePercent, 0.01f)
    }

    @Test
    fun unifiedTimelineDeduplicatesPaidObligations() {
        val now = dateMillis(2026, 6, 15)
        val paidLedger = LedgerTransaction(
            id = "tx1",
            txType = LedgerTxType.EXPENSE_PAID.name,
            amountPaise = 2_400_00L,
            category = "Utilities",
            dateMillis = dateMillis(2026, 6, 10),
            relatedEntityName = "Bill: BESCOM Electricity"
        )
        val paidObligation = FinancialObligation(
            id = "ob1",
            name = "BESCOM Electricity",
            category = ObligationCategory.ELECTRICITY.name,
            amountPaise = 2_400_00L,
            dueDateMillis = dateMillis(2026, 6, 10),
            status = ObligationStatus.PAID.name
        )
        val upcomingObligation = FinancialObligation(
            id = "ob2",
            name = "Airtel Fiber",
            category = ObligationCategory.INTERNET.name,
            amountPaise = 999_00L,
            dueDateMillis = dateMillis(2026, 6, 20),
            status = ObligationStatus.UPCOMING.name
        )

        val timeline = FinancialIntelligenceEngine.buildUnifiedActivityTimeline(
            ledger = listOf(paidLedger),
            accounts = emptyList(),
            obligations = listOf(paidObligation, upcomingObligation),
            loans = emptyList(),
            nowMillis = now
        )

        assertEquals(2, timeline.size)
        assertTrue(timeline.any { it.eventType == ActivityEventCategory.BILL_PAID && it.id == "tx_tx1" })
        assertTrue(timeline.any { it.eventType == ActivityEventCategory.BILL_DUE && it.id == "obl_due_ob2" })
        assertFalse(timeline.any { it.id == "obl_due_ob1" })
    }

    @Test
    fun learnedCategoryRuleOverridesBuiltInHeuristics() {
        val rules = listOf(
            CategoryRule(
                id = "r1",
                keyword = "swiggy",
                category = "Family Expenses",
                txDirection = "EXPENSE",
                active = true
            )
        )
        val matched = FinancialIntelligenceEngine.suggestCategoryForText(
            text = "Swiggy Instamart groceries",
            direction = "EXPENSE",
            learnedRules = rules
        )
        assertEquals("Family Expenses", matched)

        val fallback = FinancialIntelligenceEngine.suggestCategoryForText(
            text = "Uber airport cab",
            direction = "EXPENSE",
            learnedRules = rules
        )
        assertEquals("Transportation", fallback)
    }

    @Test
    fun recurringExpenseDetectionIdentifiesMonthlyPatternAndRespectsDismissal() {
        val now = dateMillis(2026, 6, 25)
        val ledger = listOf(
            LedgerTransaction(id = "e1", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 649_00L, category = "Subscriptions", dateMillis = dateMillis(2026, 4, 5), notes = "Netflix Plan"),
            LedgerTransaction(id = "e2", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 649_00L, category = "Subscriptions", dateMillis = dateMillis(2026, 5, 5), notes = "Netflix Plan"),
            LedgerTransaction(id = "e3", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 649_00L, category = "Subscriptions", dateMillis = dateMillis(2026, 6, 5), notes = "Netflix Plan")
        )
        val detected = FinancialIntelligenceEngine.detectRecurringExpenses(
            ledger = ledger,
            existingObligations = emptyList(),
            dismissedIds = emptySet(),
            nowMillis = now
        )
        assertTrue("Expected Netflix recurring pattern to be detected", detected.isNotEmpty())
        assertEquals("Monthly", detected.first().frequencyLabel)

        val afterDismiss = FinancialIntelligenceEngine.detectRecurringExpenses(
            ledger = ledger,
            existingObligations = emptyList(),
            dismissedIds = setOf(detected.first().id),
            nowMillis = now
        )
        assertTrue(afterDismiss.isEmpty())
    }

    @Test
    fun borrowerDelayPatternRequiresMinimumSampleSize() {
        val now = dateMillis(2026, 6, 20)
        val b1 = BorrowerProfile(id = "b1", name = "Ravi")
        val l1 = LendingRecord(
            id = "l1",
            borrowerId = "b1",
            borrowerName = "Ravi",
            principalPaise = 100_000_00L,
            lendingDateMillis = dateMillis(2026, 1, 1),
            expectedRepaymentDateMillis = dateMillis(2026, 5, 1),
            interestApplicable = true,
            interestRateBps = 200L,
            ratePeriod = RatePeriod.MONTHLY.name,
            interestType = InterestType.SIMPLE.name
        )
        val singleRepayment = listOf(
            RepaymentRecord(
                id = "rep1",
                lendingId = "l1",
                borrowerId = "b1",
                borrowerName = "Ravi",
                amountPaise = 10_000_00L,
                principalAllocatedPaise = 10_000_00L,
                repaymentDateMillis = dateMillis(2026, 5, 15)
            )
        )
        val summaries = LendingInterestEngine.summarizeBorrowers(listOf(b1), listOf(l1), singleRepayment, now)
        val intel = FinancialIntelligenceEngine.computeLendingPortfolioIntelligence(summaries, singleRepayment, now)
        assertEquals(1, intel.borrowerBehaviors.size)
        assertFalse(intel.borrowerBehaviors.first().hasSufficientHistory)
        assertTrue(intel.borrowerBehaviors.first().observationLabel.contains("Insufficient", ignoreCase = true))
    }

    @Test
    fun scenarioForecastsMaintainOptimisticExpectedConservativeOrdering() {
        val now = dateMillis(2026, 6, 15)
        val ledger = listOf(
            LedgerTransaction(id = "inc1", txType = LedgerTxType.INCOME_RECEIVED.name, amountPaise = 100_000_00L, category = "Salary", dateMillis = dateMillis(2026, 6, 1), recurring = true),
            LedgerTransaction(id = "exp1", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 40_000_00L, category = "Food", dateMillis = dateMillis(2026, 6, 5), recurring = true)
        )
        val scenarios = FinancialIntelligenceEngine.computeScenarioForecasts(
            startingLiquidityPaise = 200_000_00L,
            lendings = emptyList(),
            loans = emptyList(),
            ledger = ledger,
            reminders = emptyList(),
            obligations = emptyList(),
            nowMillis = now
        )
        assertEquals(5, scenarios.size)
        scenarios.forEach { s ->
            assertTrue(
                "Optimistic (${s.optimisticBalancePaise}) should be >= Expected (${s.expectedBalancePaise})",
                s.optimisticBalancePaise >= s.expectedBalancePaise
            )
            assertTrue(
                "Expected (${s.expectedBalancePaise}) should be >= Conservative (${s.conservativeBalancePaise})",
                s.expectedBalancePaise >= s.conservativeBalancePaise
            )
        }
    }

    @Test
    fun whatIfSimulationHandlesPurchaseSavingsBoostAndSipWithoutMutation() {
        val now = dateMillis(2026, 6, 15)
        val ledger = listOf(
            LedgerTransaction(id = "inc1", txType = LedgerTxType.INCOME_RECEIVED.name, amountPaise = 100_000_00L, category = "Salary", dateMillis = dateMillis(2026, 6, 1), recurring = true),
            LedgerTransaction(id = "exp1", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 40_000_00L, category = "Rent", dateMillis = dateMillis(2026, 6, 2), recurring = true)
        )
        val sim = FinancialAnalyticsEngine.runWhatIfSimulation(
            input = WhatIfScenarioInput(
                oneTimePurchasePaise = 50_000_00L,
                monthlySavingsIncreasePaise = 10_000_00L,
                monthlyInvestmentSipPaise = 5_000_00L,
                horizonMonths = 12
            ),
            startingLiquidityPaise = 150_000_00L,
            lendings = emptyList(),
            loans = emptyList(),
            ledger = ledger,
            reminders = emptyList(),
            nowMillis = now
        )
        assertTrue(sim.projectedInvestmentCorpusPaise > 60_000_00L)
        assertNotNull(sim.goalImpactSummary)
        assertTrue(sim.simulatedMonthlyProjections.size == 12)
    }

    @Test
    fun globalSearchFiltersObligationsDocumentsAndTimeWindows() {
        val now = dateMillis(2026, 6, 20)
        val obligations = listOf(
            FinancialObligation(id = "ob1", name = "HDFC Credit Card", category = ObligationCategory.CREDIT_CARD.name, amountPaise = 15_000_00L, dueDateMillis = dateMillis(2026, 6, 25))
        )
        val docs = listOf(
            FinancialDocument(id = "d1", title = "HDFC Statement June", docType = DocumentType.CREDIT_CARD_STATEMENT.name, extractedAmountPaise = 15_000_00L)
        )
        val ledger = listOf(
            LedgerTransaction(id = "t1", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 500_00L, category = "Food", dateMillis = dateMillis(2026, 6, 15), notes = "Swiggy lunch"),
            LedgerTransaction(id = "t2", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 500_00L, category = "Food", dateMillis = dateMillis(2025, 1, 10), notes = "Old food bill")
        )
        val cardSearch = FinancialAnalyticsEngine.performGlobalSearch(
            query = "HDFC",
            borrowers = emptyList(),
            loans = emptyList(),
            ledger = ledger,
            accounts = emptyList(),
            obligations = obligations,
            documents = docs,
            nowMillis = now
        )
        assertEquals(1, cardSearch.obligations.size)
        assertEquals(1, cardSearch.documents.size)

        val foodThisMonth = FinancialAnalyticsEngine.performGlobalSearch(
            query = "food this month",
            borrowers = emptyList(),
            loans = emptyList(),
            ledger = ledger,
            accounts = emptyList(),
            obligations = obligations,
            documents = docs,
            nowMillis = now
        )
        assertEquals(1, foodThisMonth.transactions.size)
        assertEquals("t1", foodThisMonth.transactions.first().id)
    }

    @Test
    fun goalFeasibilityComputesRequiredMonthlyAndStatus() {
        val now = dateMillis(2026, 6, 15)
        val goal = FinancialGoal(
            id = "g1",
            title = "Emergency Fund",
            category = GoalCategory.EMERGENCY_FUND.name,
            targetAmountPaise = 600_000_00L,
            currentAmountPaise = 100_000_00L,
            targetDateMillis = FinanceDateUtils.addMonths(now, 10)
        )
        val accounts = listOf(FinancialAccount(id = "a1", name = "Bank", currentBalancePaise = 100_000_00L))
        val range = DateRangeFilter(DateRangePreset.THIS_MONTH, dateMillis(2026, 6, 1), dateMillis(2026, 6, 30))
        val metrics = FinancialAnalyticsEngine.computeDashboardMetrics(
            accounts = accounts,
            borrowerSummaries = emptyList(),
            loanValuations = emptyList(),
            ledger = listOf(
                LedgerTransaction(id = "i1", txType = LedgerTxType.INCOME_RECEIVED.name, amountPaise = 100_000_00L, category = "Salary", dateMillis = dateMillis(2026, 6, 2)),
                LedgerTransaction(id = "e1", txType = LedgerTxType.EXPENSE_PAID.name, amountPaise = 30_000_00L, category = "Rent", dateMillis = dateMillis(2026, 6, 3))
            ),
            dateRange = range,
            nowMillis = now
        )
        val assessment = FinancialIntelligenceEngine.computeGoalFeasibility(listOf(goal), metrics, now)
        assertEquals(1, assessment.size)
        assertTrue(assessment.first().feasibleAtCurrentRate)
        assertTrue(assessment.first().statusLabel.contains("On Track"))
    }

    @Test
    fun purchaseRefundPairingComputesTrueNetSpending() {
        val now = dateMillis(2026, 6, 20)
        val ledger = listOf(
            LedgerTransaction(
                id = "sal_1",
                txType = LedgerTxType.INCOME_RECEIVED.name,
                amountPaise = 100_000_00L,
                category = "Salary",
                dateMillis = dateMillis(2026, 6, 1)
            ),
            LedgerTransaction(
                id = "exp_amazon_linked",
                txType = LedgerTxType.EXPENSE_PAID.name,
                amountPaise = 15_000_00L,
                category = "Shopping",
                relatedEntityName = "Amazon",
                dateMillis = dateMillis(2026, 6, 10)
            ),
            LedgerTransaction(
                id = "ref_amazon_linked",
                txType = LedgerTxType.INCOME_RECEIVED.name,
                amountPaise = 5_000_00L,
                category = "Refunds",
                relatedEntityId = "exp_amazon_linked",
                relatedEntityName = "Refund for Amazon",
                dateMillis = dateMillis(2026, 6, 12)
            ),
            LedgerTransaction(
                id = "exp_flipkart_unlinked",
                txType = LedgerTxType.EXPENSE_PAID.name,
                amountPaise = 4_000_00L,
                category = "Shopping",
                relatedEntityName = "Flipkart",
                dateMillis = dateMillis(2026, 6, 14)
            ),
            LedgerTransaction(
                id = "ref_flipkart_unlinked",
                txType = LedgerTxType.INCOME_RECEIVED.name,
                amountPaise = 4_000_00L,
                category = "Refunds",
                relatedEntityName = "Flipkart",
                dateMillis = dateMillis(2026, 6, 16)
            ),
            LedgerTransaction(
                id = "exp_food",
                txType = LedgerTxType.EXPENSE_PAID.name,
                amountPaise = 6_000_00L,
                category = "Food",
                relatedEntityName = "Swiggy",
                dateMillis = dateMillis(2026, 6, 18)
            )
        )

        val intel = FinancialIntelligenceEngine.computeSpendingIntelligence(ledger, now)
        // Gross: 15k + 4k + 6k = 25k; Refunds matched: 5k + 4k = 9k; Net spend: 16k
        assertEquals(25_000_00L, intel.grossThisMonthSpendPaise)
        assertEquals(9_000_00L, intel.thisMonthRefundedPaise)
        assertEquals(16_000_00L, intel.thisMonthSpendPaise)
        val shoppingNet = intel.categoryBreakdown.first { it.category == "Shopping" }.currentMonthPaise
        assertEquals(10_000_00L, shoppingNet)
        // Savings rate = (100k - 16k) / 100k = 84%
        assertEquals(84f, intel.savingsRatePercent, 0.5f)
    }
}
