package com.example

import com.example.data.model.AccountType
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalAllocationStatus
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalReturnEvent
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.DashboardMetrics
import com.example.data.model.FinancialAccount
import com.example.data.model.LoanCalcMethod
import com.example.data.model.LoanRecord
import com.example.data.model.WhatIfScenarioInput
import com.example.domain.engine.CapitalFlowEngine
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.LoanEmiEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapitalFlowEngineUnitTest {

    @Test
    fun loanToCapitalUtilizationAndArbitrageCalculatesAccuratelyWithoutDoubleCounting() {
        val now = FinanceDateUtils.startOfDay(System.currentTimeMillis())
        val start = now - 365L * 86_400_000L

        // ₹10,00,000 personal loan @ 11% for 36 months
        val emi = LoanEmiEngine.calculateEmiPaise(
            principalPaise = 10_00_000_00L,
            annualRateBps = 1100L,
            tenureMonths = 36,
            method = LoanCalcMethod.REDUCING_BALANCE
        )
        val loan = LoanRecord(
            id = "loan_personal_1",
            userId = "u1",
            loanName = "HDFC Personal Loan",
            lenderName = "HDFC Bank",
            originalPrincipalPaise = 10_00_000_00L,
            disbursementDateMillis = start,
            interestRateBps = 1100L,
            tenureMonths = 36L,
            emiAmountPaise = emi,
            emiStartDateMillis = start + 30L * 86_400_000L,
            processingFeePaise = 10_000_00L
        )
        val loanVal = LoanEmiEngine.evaluateLoan(loan, emptyList(), now)

        // Manual mutual fund holding linked to allocation (₹1,50,000 invested -> ₹1,80,000 current value)
        val mfAccount = FinancialAccount(
            id = "acc_mf_1",
            userId = "u1",
            name = "Nifty 50 Index Fund",
            accountType = AccountType.MUTUAL_FUND.name,
            manualAsset = true,
            openingBalancePaise = 1_50_000_00L,
            currentBalancePaise = 1_80_000_00L,
            investedCapitalPaise = 1_50_000_00L,
            fundingSourceLabel = "HDFC Personal Loan"
        )

        val allocBusiness = CapitalAllocation(
            id = "alloc_biz",
            userId = "u1",
            rootSourceType = CapitalSourceType.LOAN.name,
            rootSourceId = loan.id,
            rootSourceName = loan.loanName,
            sourceType = CapitalSourceType.LOAN.name,
            sourceId = loan.id,
            sourceName = loan.loanName,
            destinationType = CapitalDestinationType.BUSINESS.name,
            destinationName = "Retail Inventory",
            amountPaise = 3_00_000_00L,
            allocationDateMillis = start,
            returnMethod = CapitalReturnMethod.ACTUAL_REALIZED.name,
            realizedReturnPaise = 1_20_000_00L,
            status = CapitalAllocationStatus.ACTIVE.name
        )

        // Multi-hop: ₹1,00,000 forwarded from alloc_biz into child allocation (must NOT double-count principal!)
        val allocChild = CapitalAllocation(
            id = "alloc_biz_child",
            userId = "u1",
            rootSourceType = CapitalSourceType.LOAN.name,
            rootSourceId = loan.id,
            rootSourceName = loan.loanName,
            sourceType = CapitalSourceType.ALLOCATION_RECYCLE.name,
            sourceId = allocBusiness.id,
            sourceName = allocBusiness.destinationName,
            parentAllocationId = allocBusiness.id,
            destinationType = CapitalDestinationType.INVESTMENT.name,
            destinationName = "Sovereign Gold",
            amountPaise = 1_00_000_00L,
            allocationDateMillis = start + 60L * 86_400_000L,
            returnMethod = CapitalReturnMethod.VARIABLE_MARKET.name,
            currentValuationPaise = 1_25_000_00L,
            status = CapitalAllocationStatus.ACTIVE.name
        )

        val allocMf = CapitalAllocation(
            id = "alloc_mf",
            userId = "u1",
            rootSourceType = CapitalSourceType.LOAN.name,
            rootSourceId = loan.id,
            rootSourceName = loan.loanName,
            sourceType = CapitalSourceType.LOAN.name,
            sourceId = loan.id,
            sourceName = loan.loanName,
            destinationType = CapitalDestinationType.INVESTMENT.name,
            destinationEntityId = mfAccount.id,
            destinationName = mfAccount.name,
            amountPaise = 1_50_000_00L,
            allocationDateMillis = start,
            returnMethod = CapitalReturnMethod.VARIABLE_MARKET.name,
            currentValuationPaise = 1_80_000_00L,
            status = CapitalAllocationStatus.ACTIVE.name
        )

        val event = CapitalReturnEvent(
            id = "evt_1",
            userId = "u1",
            allocationId = allocBusiness.id,
            eventType = CapitalReturnEventType.RETURN_RECEIVED.name,
            amountPaise = 1_20_000_00L,
            returnPortionPaise = 1_20_000_00L,
            eventDateMillis = now
        )

        val metrics = DashboardMetrics(
            totalLiquidityPaise = 5_50_000_00L,
            totalManualAssetsPaise = 1_80_000_00L,
            totalAssetsPaise = 7_30_000_00L,
            totalLiabilitiesPaise = loanVal.principalOutstandingPaise,
            totalOutstandingLoansPaise = loanVal.principalOutstandingPaise
        )

        val summary = CapitalFlowEngine.buildDashboardSummary(
            metrics = metrics,
            accounts = listOf(mfAccount),
            loanValuations = listOf(loanVal),
            lendingValuations = emptyList(),
            allocations = listOf(allocBusiness, allocChild, allocMf),
            returnEvents = listOf(event),
            asOfMillis = now
        )

        // Verify loan utilization does NOT double count hop-1 child allocation
        assertEquals(1, summary.loanAnalyses.size)
        val loanUtil = summary.loanAnalyses.first()
        assertEquals(4_50_000_00L, loanUtil.allocatedPaise) // ₹3L + ₹1.5L (NOT + ₹1L child!)
        assertEquals(5_50_000_00L, loanUtil.unallocatedPaise) // ₹10L - ₹4.5L
        assertEquals(45.0f, loanUtil.utilizationPercent, 0.1f)

        // Realized return ₹1,20,000 + unrealized MF gain ₹30,000 + unrealized child gold gain ₹25,000 = ₹1,75,000
        assertEquals(1_20_000_00L, loanUtil.totalRealizedReturnPaise)
        assertEquals(55_000_00L, loanUtil.totalUnrealizedReturnPaise)
        assertEquals(1_75_000_00L, loanUtil.totalCombinedReturnPaise)

        // Lineage tree should have 1 root group (HDFC Personal Loan) with 2 direct root nodes and 1 child under alloc_biz
        assertEquals(1, summary.lineageGroups.size)
        val rootGroup = summary.lineageGroups.first()
        assertEquals(2, rootGroup.rootNodes.size)
        val bizNode = rootGroup.rootNodes.first { it.allocation.id == allocBusiness.id }
        assertEquals(1, bizNode.childSummaries.size)
        assertEquals(2_00_000_00L, bizNode.netRetainedPrincipalPaise) // ₹3L - ₹1L forwarded to child

        // Asset investment ROI check for Nifty 50 Index Fund
        assertEquals(1, summary.assetSummaries.size)
        val assetRoi = summary.assetSummaries.first()
        assertEquals(1_50_000_00L, assetRoi.totalInvestedCapitalPaise)
        assertEquals(30_000_00L, assetRoi.unrealizedGainLossPaise)
        assertEquals(20.0f, assetRoi.netRoiPercent, 0.2f)
    }

    @Test
    fun whatIfCapitalArbitrageAndReallocationProducesAccurateSpread() {
        val now = FinanceDateUtils.startOfDay(System.currentTimeMillis())
        val emi = LoanEmiEngine.calculateEmiPaise(5_00_000_00L, 1100L, 24, LoanCalcMethod.REDUCING_BALANCE)
        val loan = LoanRecord(
            id = "loan_arb",
            userId = "u1",
            loanName = "Personal Loan",
            lenderName = "ICICI",
            originalPrincipalPaise = 5_00_000_00L,
            disbursementDateMillis = now,
            interestRateBps = 1100L,
            tenureMonths = 24L,
            emiAmountPaise = emi,
            emiStartDateMillis = now + 30L * 86_400_000L
        )
        val loanVal = LoanEmiEngine.evaluateLoan(loan, emptyList(), now)

        val input = WhatIfScenarioInput(
            horizonMonths = 12,
            deployFromLoanId = loan.id,
            deployAmountPaise = 5_00_000_00L,
            deployExpectedAnnualReturnPercent = 18f,
            deployReturnMethod = CapitalReturnMethod.SIMPLE_INTEREST.name,
            reallocateAmountPaise = 2_00_000_00L,
            reallocateCurrentReturnPercent = 7f,
            reallocateTargetReturnPercent = 15f
        )
        val res = FinancialAnalyticsEngine.runWhatIfSimulation(
            input = input,
            startingLiquidityPaise = 2_00_000_00L,
            lendings = emptyList(),
            loans = listOf(loanVal),
            ledger = emptyList(),
            reminders = emptyList(),
            nowMillis = now
        )
        // ₹5,00,000 @ 18% simple for 12m = ₹90,000 return; @ 11% = ₹55,000 borrow cost; net = +₹35,000
        assertEquals(90_000_00L, res.simulatedExpectedReturnPaise)
        assertEquals(55_000_00L, res.simulatedBorrowingCostPaise)
        assertEquals(35_000_00L, res.simulatedArbitrageNetPaise)
        // Reallocation: ₹2,00,000 shifted from 7% to 15% = +8% = +₹16,000/yr
        assertEquals(16_000_00L, res.simulatedReallocationDeltaPaise)
        assertTrue(res.simulatedNetWorthDeltaPaise > 0L)
    }

    @Test
    fun loanToLendingLineageTracksRealizedAndAccruedInterestAgainstLoanCost() {
        val now = FinanceDateUtils.startOfDay(System.currentTimeMillis())
        val start = now - 180L * 86_400_000L

        val emi = LoanEmiEngine.calculateEmiPaise(2_00_000_00L, 1200L, 24, LoanCalcMethod.REDUCING_BALANCE)
        val loan = LoanRecord(
            id = "loan_lend_src",
            userId = "u1",
            loanName = "Axis Personal Loan",
            lenderName = "Axis Bank",
            originalPrincipalPaise = 2_00_000_00L,
            disbursementDateMillis = start,
            interestRateBps = 1200L,
            tenureMonths = 24L,
            emiAmountPaise = emi,
            emiStartDateMillis = start + 30L * 86_400_000L
        )
        val loanVal = LoanEmiEngine.evaluateLoan(loan, emptyList(), now)

        val lending = com.example.data.model.LendingRecord(
            id = "lnd_from_loan",
            userId = "u1",
            borrowerId = "brw_1",
            borrowerName = "Vikram",
            principalPaise = 1_00_000_00L,
            lendingDateMillis = start,
            interestApplicable = true,
            interestRateBps = 200L, // 2% monthly = 24% p.a.
            ratePeriod = com.example.data.model.RatePeriod.MONTHLY.name,
            interestType = com.example.data.model.InterestType.SIMPLE.name
        )
        val repayment = com.example.data.model.RepaymentRecord(
            id = "rep_from_loan",
            userId = "u1",
            lendingId = lending.id,
            borrowerId = "brw_1",
            borrowerName = "Vikram",
            amountPaise = 6_000_00L,
            principalAllocatedPaise = 0L,
            interestAllocatedPaise = 6_000_00L,
            repaymentDateMillis = start + 90L * 86_400_000L
        )
        val lendingVal = com.example.domain.engine.LendingInterestEngine.evaluateLending(
            record = lending,
            allRepayments = listOf(repayment),
            asOfDateMillis = now
        )

        val allocLending = CapitalAllocation(
            id = "alloc_lending_1",
            userId = "u1",
            rootSourceType = CapitalSourceType.LOAN.name,
            rootSourceId = loan.id,
            rootSourceName = loan.loanName,
            sourceType = CapitalSourceType.LOAN.name,
            sourceId = loan.id,
            sourceName = loan.loanName,
            destinationType = CapitalDestinationType.LENDING.name,
            destinationEntityId = lending.id,
            destinationName = "Vikram",
            amountPaise = 1_00_000_00L,
            allocationDateMillis = start,
            returnMethod = CapitalReturnMethod.SIMPLE_INTEREST.name,
            expectedReturnRateBps = 2400L,
            status = CapitalAllocationStatus.ACTIVE.name
        )

        val summary = CapitalFlowEngine.buildDashboardSummary(
            metrics = DashboardMetrics(
                totalLiabilitiesPaise = loanVal.principalOutstandingPaise,
                totalOutstandingLoansPaise = loanVal.principalOutstandingPaise
            ),
            accounts = emptyList(),
            loanValuations = listOf(loanVal),
            lendingValuations = listOf(lendingVal),
            allocations = listOf(allocLending),
            returnEvents = emptyList(),
            asOfMillis = now
        )

        assertEquals(1, summary.loanAnalyses.size)
        val loanUtil = summary.loanAnalyses.first()
        assertEquals(1_00_000_00L, loanUtil.allocatedPaise)
        assertEquals(1_00_000_00L, loanUtil.unallocatedPaise)
        assertEquals(lendingVal.interestReceivedPaise, loanUtil.totalRealizedReturnPaise)
        assertEquals(lendingVal.outstandingInterestPaise, loanUtil.totalAccruedReturnPaise)
        assertTrue(loanUtil.totalCombinedReturnPaise > loanUtil.totalBorrowingCostToDatePaise)
        assertTrue(loanUtil.isProfitableToDate)
    }
}
