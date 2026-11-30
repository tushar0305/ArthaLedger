package com.example.domain.engine

import com.example.data.model.AssetInvestmentSummary
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalAllocationStatus
import com.example.data.model.CapitalAllocationSummary
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalFlowDashboardSummary
import com.example.data.model.CapitalLineageRootGroup
import com.example.data.model.CapitalReturnEvent
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.CapitalUtilizationBreakdown
import com.example.data.model.DashboardMetrics
import com.example.data.model.FinancialAccount
import com.example.data.model.LendingValuation
import com.example.data.model.LoanStatus
import com.example.data.model.LoanUtilizationAnalysis
import com.example.data.model.LoanValuation
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Pure, deterministic Capital Flow, Fund Lineage & Borrowed-vs-Returns Arbitrage Engine.
 *
 * Accounting guarantees:
 * 1. Zero double-counting across multi-hop allocations (`parentAllocationId` chains):
 *    - Loan utilization sums only hop-1 (root) allocations from that loan.
 *    - Purpose breakdowns & returns evaluate each node's `netRetainedPrincipalPaise`
 *      (`activePrincipalPaise - directChildActivePrincipalPaise`), so passing ₹3L from
 *      Loan -> Bank -> Business -> Inventory attributes ₹3L once at its resting nodes.
 * 2. Strict separation of Realized Returns (cash received), Accrued Returns (earned, uncollected),
 *    and Unrealized Returns (market valuation gain/loss — NEVER counted as available cash).
 * 3. `BigDecimal` (`RoundingMode.HALF_UP`) precision on all paise rate/arbitrage math.
 */
object CapitalFlowEngine {

    private val MC = MathContext(16, RoundingMode.HALF_UP)
    private val BD_100 = BigDecimal(100)
    private val BD_10000 = BigDecimal(10000)
    private val BD_365 = BigDecimal(365)

    fun buildDashboardSummary(
        metrics: DashboardMetrics,
        accounts: List<FinancialAccount>,
        loanValuations: List<LoanValuation>,
        lendingValuations: List<LendingValuation>,
        allocations: List<CapitalAllocation>,
        returnEvents: List<CapitalReturnEvent>,
        asOfMillis: Long = System.currentTimeMillis()
    ): CapitalFlowDashboardSummary {
        val allocById = allocations.associateBy { it.id }
        val loanById = loanValuations.associateBy { it.loan.id }
        val lendingById = lendingValuations.associateBy { it.record.id }
        val accountById = accounts.associateBy { it.id }
        val eventsByAlloc = returnEvents.groupBy { it.allocationId }
        val childrenByParent = allocations
            .filter { !it.parentAllocationId.isNullOrBlank() && allocById.containsKey(it.parentAllocationId) }
            .groupBy { it.parentAllocationId!! }

        // Precompute direct active principal forwarded to children (to avoid double-counting)
        fun activePrincipal(a: CapitalAllocation): Long {
            val status = CapitalAllocationStatus.fromRaw(a.status)
            if (status == CapitalAllocationStatus.CLOSED || status == CapitalAllocationStatus.WRITTEN_OFF) {
                return 0L
            }
            return (a.amountPaise - a.returnedPrincipalPaise).coerceAtLeast(0L)
        }

        // Evaluate all allocations flat first, then assemble recursive trees
        val flatSummaryById = mutableMapOf<String, CapitalAllocationSummary>()

        // Pre-aggregate total allocated principal into each manual asset account for proportional valuation attribution
        val totalAllocIntoAccount = mutableMapOf<String, Long>()
        allocations.forEach { a ->
            val destId = a.destinationEntityId
            if (!destId.isNullOrBlank()) {
                val active = activePrincipal(a)
                val childSum = childrenByParent[a.id].orEmpty().sumOf { activePrincipal(it) }.coerceAtMost(active)
                val retained = (active - childSum).coerceAtLeast(0L)
                if (retained > 0L) {
                    totalAllocIntoAccount[destId] = (totalAllocIntoAccount[destId] ?: 0L) + retained
                }
            }
        }

        for (alloc in allocations) {
            val path = buildLineagePath(alloc, allocById)
            val hopDepth = (path.size - 1).coerceAtLeast(1)
            val active = activePrincipal(alloc)
            val directChildren = childrenByParent[alloc.id].orEmpty()
            val childAllocated = directChildren.sumOf { activePrincipal(it) }.coerceAtMost(active)
            val netRetained = (active - childAllocated).coerceAtLeast(0L)

            val daysActive = FinanceDateUtils.daysBetween(alloc.allocationDateMillis, asOfMillis).coerceAtLeast(0L)
            val events = eventsByAlloc[alloc.id].orEmpty()
            val destType = CapitalDestinationType.fromRaw(alloc.destinationType)
            val returnMethod = CapitalReturnMethod.fromRaw(alloc.returnMethod)

            val linkedLending = if (destType == CapitalDestinationType.LENDING && !alloc.destinationEntityId.isNullOrBlank()) {
                lendingById[alloc.destinationEntityId]
            } else null

            val linkedAccount = if (!alloc.destinationEntityId.isNullOrBlank()) {
                accountById[alloc.destinationEntityId]
            } else null

            // 1. Realized Return (strictly cash profits / interest collected)
            val eventsRealized = events
                .filter {
                    val et = CapitalReturnEventType.fromRaw(it.eventType)
                    et == CapitalReturnEventType.RETURN_RECEIVED ||
                        et == CapitalReturnEventType.EMI_FUNDED_FROM_RETURN ||
                        et == CapitalReturnEventType.PRINCIPAL_LIQUIDATION
                }
                .sumOf { it.returnPortionPaise }

            val directRealized = if (events.isNotEmpty()) eventsRealized else alloc.realizedReturnPaise
            val realizedReturnPaise = if (linkedLending != null) {
                // Authoritative lending interest collected + any explicit extra realized events
                linkedLending.interestReceivedPaise + eventsRealized
            } else {
                directRealized
            }

            // 2. Accrued Return (earned/expected unpaid interest or fixed return)
            val accruedReturnPaise = when {
                linkedLending != null -> linkedLending.outstandingInterestPaise
                netRetained <= 0L -> 0L
                else -> computeAccruedReturn(
                    principalPaise = netRetained,
                    method = returnMethod,
                    expectedAnnualRateBps = alloc.expectedReturnRateBps,
                    fixedExpectedReturnPaise = alloc.fixedExpectedReturnPaise,
                    daysActive = daysActive,
                    realizedSoFarPaise = realizedReturnPaise
                )
            }

            // 3. Current Valuation & Unrealized Return (paper gain/loss — NEVER cash)
            val (effectiveValuationPaise, unrealizedReturnPaise) = computeValuationAndUnrealized(
                alloc = alloc,
                destType = destType,
                returnMethod = returnMethod,
                activePrincipalPaise = active,
                netRetainedPrincipalPaise = netRetained,
                linkedAccount = linkedAccount,
                totalAllocIntoLinkedAccount = alloc.destinationEntityId?.let { totalAllocIntoAccount[it] } ?: 0L
            )

            val totalReturnPaise = realizedReturnPaise + accruedReturnPaise + unrealizedReturnPaise

            // 4. Pro-rata Borrowing Cost Attribution (if root source is a LOAN)
            val rootLoan = if (CapitalSourceType.fromRaw(alloc.rootSourceType) == CapitalSourceType.LOAN) {
                loanById[alloc.rootSourceId]
            } else null

            val attributedBorrowingCostPaise = if (rootLoan != null && netRetained > 0L) {
                computeProRataBorrowingCost(
                    principalSharePaise = netRetained,
                    loanValuation = rootLoan,
                    daysActive = daysActive
                )
            } else {
                0L
            }

            val netRealizedBenefit = realizedReturnPaise - attributedBorrowingCostPaise
            val netTotalBenefit = totalReturnPaise - attributedBorrowingCostPaise

            val annualizedRoiPercent = computeAnnualizedRoiPercent(
                basePrincipalPaise = if (netRetained > 0L) netRetained else alloc.amountPaise,
                totalReturnPaise = totalReturnPaise,
                daysActive = daysActive,
                fallbackRateBps = alloc.expectedReturnRateBps
            )

            val linkedStatusLabel = when {
                linkedLending != null -> "Lending · ${linkedLending.computedStatus.label}"
                linkedAccount != null -> "${com.example.data.model.AccountType.fromRaw(linkedAccount.accountType).label}"
                else -> CapitalAllocationStatus.fromRaw(alloc.status).label
            }

            flatSummaryById[alloc.id] = CapitalAllocationSummary(
                allocation = alloc,
                hopDepth = hopDepth,
                lineagePath = path,
                activePrincipalPaise = active,
                childAllocatedPaise = childAllocated,
                netRetainedPrincipalPaise = netRetained,
                currentValuationPaise = effectiveValuationPaise,
                realizedReturnPaise = realizedReturnPaise,
                accruedReturnPaise = accruedReturnPaise,
                unrealizedReturnPaise = unrealizedReturnPaise,
                totalReturnPaise = totalReturnPaise,
                attributedBorrowingCostPaise = attributedBorrowingCostPaise,
                netRealizedBenefitPaise = netRealizedBenefit,
                netTotalBenefitPaise = netTotalBenefit,
                annualizedRoiPercent = annualizedRoiPercent,
                daysActive = daysActive,
                linkedStatusLabel = linkedStatusLabel
            )
        }

        // Attach child summaries recursively with cycle guard
        fun attachChildren(id: String, visited: Set<String> = emptySet()): CapitalAllocationSummary? {
            val base = flatSummaryById[id] ?: return null
            if (id in visited) return base
            val nextVisited = visited + id
            val kids = childrenByParent[id].orEmpty()
                .sortedBy { it.allocationDateMillis }
                .mapNotNull { attachChildren(it.id, nextVisited) }
            return base.copy(childSummaries = kids)
        }

        val allSummaries = allocations
            .sortedByDescending { it.allocationDateMillis }
            .mapNotNull { flatSummaryById[it.id] }

        // 5. Loan Utilization & Arbitrage Analyses
        val loanAnalyses = loanValuations.map { lv ->
            analyzeLoanUtilization(
                loanValuation = lv,
                allSummaries = allSummaries,
                attachChildren = ::attachChildren,
                asOfMillis = asOfMillis
            )
        }.sortedByDescending { it.loanValuation.principalOutstandingPaise }

        // 6. Enhanced Investment & Asset Summaries
        val assetSummaries = summarizeInvestmentsAndAssets(
            accounts = accounts.filter { !it.archived && it.manualAsset },
            allSummaries = allSummaries,
            returnEvents = returnEvents
        )

        // 7. Utilization Breakdown by Purpose (uses netRetainedPrincipalPaise — ZERO double counting!)
        val totalRetained = allSummaries.sumOf { it.netRetainedPrincipalPaise }
        val utilizationByPurpose = CapitalDestinationType.entries.mapNotNull { dest ->
            val matching = allSummaries.filter { CapitalDestinationType.fromRaw(it.allocation.destinationType) == dest }
            val retainedSum = matching.sumOf { it.netRetainedPrincipalPaise }
            if (matching.isEmpty() && retainedSum == 0L) {
                null
            } else {
                CapitalUtilizationBreakdown(
                    destinationType = dest,
                    allocatedPrincipalPaise = retainedSum,
                    sharePercent = if (totalRetained > 0L) {
                        ((retainedSum.toDouble() / totalRetained.toDouble()) * 100.0).toFloat()
                    } else 0f,
                    realizedReturnPaise = matching.sumOf { it.realizedReturnPaise },
                    accruedReturnPaise = matching.sumOf { it.accruedReturnPaise },
                    unrealizedReturnPaise = matching.sumOf { it.unrealizedReturnPaise },
                    allocationCount = matching.size
                )
            }
        }.sortedByDescending { it.allocatedPrincipalPaise }

        // 8. Lineage Groups by Root Source
        val rootAllocations = allocations.filter {
            it.parentAllocationId.isNullOrBlank() || !allocById.containsKey(it.parentAllocationId)
        }
        val lineageGroups = rootAllocations
            .groupBy { "${it.rootSourceType}::${it.rootSourceId}" }
            .values
            .map { groupRoots ->
                val sample = groupRoots.first()
                val rType = CapitalSourceType.fromRaw(sample.rootSourceType)
                val rId = sample.rootSourceId
                val rName = sample.rootSourceName.ifBlank { sample.sourceName }
                val rootNodes = groupRoots
                    .sortedBy { it.allocationDateMillis }
                    .mapNotNull { attachChildren(it.id) }
                val groupAll = allSummaries.filter {
                    it.allocation.rootSourceType == sample.rootSourceType && it.allocation.rootSourceId == rId
                }
                val allocatedFromRoot = groupRoots.sumOf { it.amountPaise }
                val totalSourceAmt = when (rType) {
                    CapitalSourceType.LOAN -> loanById[rId]?.originalPrincipalPaise ?: allocatedFromRoot
                    CapitalSourceType.ACCOUNT -> accountById[rId]?.currentBalancePaise?.plus(allocatedFromRoot) ?: allocatedFromRoot
                    else -> allocatedFromRoot
                }
                val unallocated = (totalSourceAmt - allocatedFromRoot).coerceAtLeast(0L)
                CapitalLineageRootGroup(
                    rootSourceType = rType,
                    rootSourceId = rId,
                    rootSourceName = rName,
                    totalSourceAmountPaise = totalSourceAmt,
                    totalAllocatedPaise = allocatedFromRoot,
                    unallocatedPaise = unallocated,
                    rootNodes = rootNodes,
                    totalReturnPaise = groupAll.sumOf { it.totalReturnPaise },
                    borrowingCostPaise = if (rType == CapitalSourceType.LOAN) {
                        loanAnalyses.firstOrNull { it.loanValuation.loan.id == rId }?.totalBorrowingCostToDatePaise
                            ?: groupAll.sumOf { it.attributedBorrowingCostPaise }
                    } else 0L
                )
            }
            .sortedByDescending { it.totalAllocatedPaise }

        // 9. Top-level Capital Structure Metrics (strictly non-double-counted)
        val activeLoans = loanAnalyses.filter { LoanStatus.fromRaw(it.loanValuation.loan.status) == LoanStatus.ACTIVE && it.loanValuation.principalOutstandingPaise > 0L }
        val totalDisbursedLoansPaise = activeLoans.sumOf { it.disbursedPaise }
        val allocatedLoanCapitalPaise = activeLoans.sumOf { it.allocatedPaise }
        val unallocatedLoanCapitalPaise = activeLoans.sumOf { it.unallocatedPaise }

        val ownCapitalPaise = (metrics.totalAssetsPaise - metrics.totalLiabilitiesPaise).coerceAtLeast(0L)
        val borrowedCapitalOutstandingPaise = metrics.totalOutstandingLoansPaise

        // Manual asset investments + unlinked active business/investment capital allocations
        val unlinkedInvestedAllocations = allSummaries
            .filter {
                val d = CapitalDestinationType.fromRaw(it.allocation.destinationType)
                (d == CapitalDestinationType.INVESTMENT || d == CapitalDestinationType.BUSINESS) &&
                    (it.allocation.destinationEntityId.isNullOrBlank() || !accountById.containsKey(it.allocation.destinationEntityId))
            }
            .sumOf { it.netRetainedPrincipalPaise }

        val investedCapitalPaise = metrics.totalManualAssetsPaise + unlinkedInvestedAllocations
        val lentCapitalPaise = metrics.totalMoneyLentPrincipalPaise

        val totalBorrowingCostToDate = loanAnalyses.sumOf { it.totalBorrowingCostToDatePaise }
        val totalProjectedBorrowingCost = loanAnalyses.sumOf { it.totalProjectedBorrowingCostPaise }
        val totalRealizedReturn = allSummaries.sumOf { it.realizedReturnPaise }
        val totalAccruedReturn = allSummaries.sumOf { it.accruedReturnPaise }
        val totalUnrealizedReturn = allSummaries.sumOf { it.unrealizedReturnPaise }

        val mostExpensiveLoan = activeLoans.maxByOrNull { it.totalProjectedBorrowingCostPaise }
        val bestArbitrageLoan = activeLoans
            .filter { it.allocatedPaise > 0L }
            .maxByOrNull { it.arbitrageSpreadPercent }

        return CapitalFlowDashboardSummary(
            ownCapitalPaise = ownCapitalPaise,
            borrowedCapitalOutstandingPaise = borrowedCapitalOutstandingPaise,
            totalDisbursedLoansPaise = totalDisbursedLoansPaise,
            allocatedLoanCapitalPaise = allocatedLoanCapitalPaise,
            unallocatedLoanCapitalPaise = unallocatedLoanCapitalPaise,
            investedCapitalPaise = investedCapitalPaise,
            lentCapitalPaise = lentCapitalPaise,
            totalActiveAllocatedPaise = totalRetained,
            totalBorrowingCostToDatePaise = totalBorrowingCostToDate,
            totalProjectedBorrowingCostPaise = totalProjectedBorrowingCost,
            totalRealizedReturnPaise = totalRealizedReturn,
            totalAccruedReturnPaise = totalAccruedReturn,
            totalUnrealizedReturnPaise = totalUnrealizedReturn,
            netRealizedBenefitPaise = totalRealizedReturn - totalBorrowingCostToDate,
            netTotalBenefitPaise = (totalRealizedReturn + totalAccruedReturn + totalUnrealizedReturn) - totalBorrowingCostToDate,
            totalOutstandingLiabilitiesPaise = metrics.totalLiabilitiesPaise,
            utilizationByPurpose = utilizationByPurpose,
            loanAnalyses = loanAnalyses,
            assetSummaries = assetSummaries,
            allocationSummaries = allSummaries,
            lineageGroups = lineageGroups,
            mostExpensiveLoan = mostExpensiveLoan,
            bestArbitrageLoan = bestArbitrageLoan
        )
    }

    private fun analyzeLoanUtilization(
        loanValuation: LoanValuation,
        allSummaries: List<CapitalAllocationSummary>,
        attachChildren: (String) -> CapitalAllocationSummary?,
        asOfMillis: Long
    ): LoanUtilizationAnalysis {
        val loan = loanValuation.loan
        val linked = allSummaries.filter {
            CapitalSourceType.fromRaw(it.allocation.rootSourceType) == CapitalSourceType.LOAN &&
                it.allocation.rootSourceId == loan.id
        }
        val rootLinked = linked.filter { it.allocation.parentAllocationId.isNullOrBlank() }
        val rootTrees = rootLinked.mapNotNull { attachChildren(it.allocation.id) }

        val disbursedPaise = loanValuation.originalPrincipalPaise
        // Sum ONLY hop-1 allocations to prevent double-counting chained hops!
        val allocatedPaise = rootLinked.sumOf { it.allocation.amountPaise }
        val unallocatedPaise = (disbursedPaise - allocatedPaise).coerceAtLeast(0L)
        val utilizationPercent = if (disbursedPaise > 0L) {
            ((allocatedPaise.toDouble() / disbursedPaise.toDouble()) * 100.0).coerceIn(0.0, 100.0).toFloat()
        } else 0f

        val feesPaise = loan.processingFeePaise + loan.otherChargesPaise
        val daysSinceDisbursement = FinanceDateUtils.daysBetween(loan.disbursementDateMillis, asOfMillis).coerceAtLeast(0L)
        val estimatedAccruedLoanInterest = if (loanValuation.interestPaidPaise == 0L && daysSinceDisbursement > 0L) {
            computeSimpleInterest(loanValuation.principalOutstandingPaise, loan.interestRateBps, daysSinceDisbursement)
        } else {
            0L
        }
        val totalBorrowingCostToDate = maxOf(loanValuation.interestPaidPaise, estimatedAccruedLoanInterest) + feesPaise
        val totalProjectedBorrowingCost = loanValuation.interestPaidPaise + loanValuation.remainingInterestEstimatePaise + feesPaise

        val totalRealized = linked.sumOf { it.realizedReturnPaise }
        val totalAccrued = linked.sumOf { it.accruedReturnPaise }
        val totalUnrealized = linked.sumOf { it.unrealizedReturnPaise }
        val totalCombined = totalRealized + totalAccrued + totalUnrealized

        val netArbitrageRealized = totalRealized - totalBorrowingCostToDate
        val netArbitrageTotal = totalCombined - totalBorrowingCostToDate

        val borrowingRatePercent = loan.interestRateBps / 100f

        // Compute weighted effective return rate across deployed resting capital
        val retainedSum = linked.sumOf { it.netRetainedPrincipalPaise }
        val effectiveReturnRatePercent = if (retainedSum > 0L) {
            val weighted = linked.sumOf { s ->
                s.annualizedRoiPercent.toDouble() * s.netRetainedPrincipalPaise.toDouble()
            }
            (weighted / retainedSum.toDouble()).toFloat()
        } else {
            0f
        }

        val spreadPercent = if (allocatedPaise > 0L) effectiveReturnRatePercent - borrowingRatePercent else -borrowingRatePercent
        val isProfitableToDate = netArbitrageTotal >= 0L && (allocatedPaise > 0L)

        val verdictLabel = when {
            allocatedPaise == 0L -> "Unallocated · Accruing ${IndianCurrencyFormatter.formatBpsAsPercent(loan.interestRateBps)} cost"
            netArbitrageRealized >= 0L -> "Cash-flow positive (+${IndianCurrencyFormatter.formatPaise(netArbitrageRealized)} realized)"
            netArbitrageTotal >= 0L -> "Net positive with accrued/paper gains"
            else -> "Net borrowing cost exceeds returns by ${IndianCurrencyFormatter.formatPaise(-netArbitrageTotal)}"
        }

        return LoanUtilizationAnalysis(
            loanValuation = loanValuation,
            disbursedPaise = disbursedPaise,
            allocatedPaise = allocatedPaise,
            unallocatedPaise = unallocatedPaise,
            utilizationPercent = utilizationPercent,
            rootAllocations = rootTrees,
            allLinkedAllocations = linked,
            totalBorrowingCostToDatePaise = totalBorrowingCostToDate,
            totalProjectedBorrowingCostPaise = totalProjectedBorrowingCost,
            totalRealizedReturnPaise = totalRealized,
            totalAccruedReturnPaise = totalAccrued,
            totalUnrealizedReturnPaise = totalUnrealized,
            totalCombinedReturnPaise = totalCombined,
            netArbitrageRealizedPaise = netArbitrageRealized,
            netArbitrageTotalPaise = netArbitrageTotal,
            borrowingRatePercent = borrowingRatePercent,
            effectiveReturnRatePercent = effectiveReturnRatePercent,
            arbitrageSpreadPercent = spreadPercent,
            isProfitableToDate = isProfitableToDate,
            verdictLabel = verdictLabel
        )
    }

    fun summarizeInvestmentsAndAssets(
        accounts: List<FinancialAccount>,
        allSummaries: List<CapitalAllocationSummary>,
        returnEvents: List<CapitalReturnEvent>
    ): List<AssetInvestmentSummary> {
        val eventsByAlloc = returnEvents.groupBy { it.allocationId }

        return accounts.map { acc ->
            val linkedAllocs = allSummaries.filter { it.allocation.destinationEntityId == acc.id }
            val linkedEvents = linkedAllocs.flatMap { eventsByAlloc[it.allocation.id].orEmpty() }

            val contributionsFromEvents = linkedEvents
                .filter { CapitalReturnEventType.fromRaw(it.eventType) == CapitalReturnEventType.CAPITAL_CONTRIBUTION }
                .sumOf { it.amountPaise }

            val withdrawalsFromEvents = linkedEvents
                .filter { CapitalReturnEventType.fromRaw(it.eventType) == CapitalReturnEventType.PRINCIPAL_LIQUIDATION }
                .sumOf { it.principalPortionPaise }

            val baseOriginal = when {
                acc.investedCapitalPaise > 0L -> acc.investedCapitalPaise
                acc.openingBalancePaise > 0L -> acc.openingBalancePaise
                linkedAllocs.isNotEmpty() -> linkedAllocs.sumOf { it.allocation.amountPaise }
                else -> acc.currentBalancePaise
            }

            val totalInvested = (baseOriginal + contributionsFromEvents - withdrawalsFromEvents).coerceAtLeast(0L)
            val currentVal = acc.currentBalancePaise.coerceAtLeast(0L)
            val realizedFromAllocs = linkedAllocs.sumOf { it.realizedReturnPaise }
            val realizedReturns = maxOf(acc.realizedReturnsPaise, realizedFromAllocs)
            val unrealizedGainLoss = currentVal - totalInvested
            val netReturn = realizedReturns + unrealizedGainLoss
            val netRoiPercent = if (totalInvested > 0L) {
                ((netReturn.toDouble() / totalInvested.toDouble()) * 100.0).toFloat()
            } else 0f

            val fundingSources = mutableListOf<Pair<String, Long>>()
            linkedAllocs.forEach { s ->
                val label = s.allocation.rootSourceName.ifBlank { s.allocation.sourceName }
                fundingSources.add(label to s.netRetainedPrincipalPaise.coerceAtLeast(s.allocation.amountPaise))
            }
            if (fundingSources.isEmpty() && !acc.fundingSourceLabel.isNullOrBlank()) {
                fundingSources.add(acc.fundingSourceLabel to totalInvested)
            } else if (fundingSources.isEmpty()) {
                fundingSources.add("Own Capital" to totalInvested)
            }

            val associatedLiability = linkedAllocs
                .filter { CapitalSourceType.fromRaw(it.allocation.rootSourceType) == CapitalSourceType.LOAN }
                .sumOf { it.netRetainedPrincipalPaise }

            AssetInvestmentSummary(
                account = acc,
                originalInvestedCapitalPaise = baseOriginal,
                additionalContributionsPaise = contributionsFromEvents,
                totalInvestedCapitalPaise = totalInvested,
                partialWithdrawalsPaise = withdrawalsFromEvents,
                currentValuationPaise = currentVal,
                realizedReturnsPaise = realizedReturns,
                unrealizedGainLossPaise = unrealizedGainLoss,
                netReturnPaise = netReturn,
                netRoiPercent = netRoiPercent,
                linkedFundingSources = fundingSources,
                associatedLiabilityPaise = associatedLiability
            )
        }.sortedByDescending { it.currentValuationPaise }
    }

    fun buildLineagePath(
        allocation: CapitalAllocation,
        allocById: Map<String, CapitalAllocation>
    ): List<String> {
        val chain = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var current: CapitalAllocation? = allocation
        var rootLabel = allocation.rootSourceName.ifBlank { allocation.sourceName }
        while (current != null && current.id !in visited) {
            visited.add(current.id)
            chain.add(current.destinationName.ifBlank { CapitalDestinationType.fromRaw(current.destinationType).shortLabel })
            val parentId = current.parentAllocationId
            if (parentId.isNullOrBlank()) {
                rootLabel = current.rootSourceName.ifBlank { current.sourceName }
                break
            }
            val parent = allocById[parentId]
            if (parent == null) {
                rootLabel = current.rootSourceName.ifBlank { current.sourceName }
                break
            }
            current = parent
        }
        chain.add(rootLabel)
        return chain.reversed()
    }

    fun computeAccruedReturn(
        principalPaise: Long,
        method: CapitalReturnMethod,
        expectedAnnualRateBps: Long,
        fixedExpectedReturnPaise: Long,
        daysActive: Long,
        realizedSoFarPaise: Long
    ): Long {
        if (principalPaise <= 0L) return 0L
        val grossExpected = when (method) {
            CapitalReturnMethod.SIMPLE_INTEREST -> {
                if (expectedAnnualRateBps <= 0L || daysActive <= 0L) 0L
                else computeSimpleInterest(principalPaise, expectedAnnualRateBps, daysActive)
            }
            CapitalReturnMethod.COMPOUND_INTEREST -> {
                if (expectedAnnualRateBps <= 0L || daysActive <= 0L) 0L
                else computeCompoundInterest(principalPaise, expectedAnnualRateBps, daysActive)
            }
            CapitalReturnMethod.FIXED_RETURN -> fixedExpectedReturnPaise.coerceAtLeast(0L)
            CapitalReturnMethod.ACTUAL_REALIZED,
            CapitalReturnMethod.VARIABLE_MARKET,
            CapitalReturnMethod.NONE -> 0L
        }
        return (grossExpected - realizedSoFarPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    private fun computeValuationAndUnrealized(
        alloc: CapitalAllocation,
        destType: CapitalDestinationType,
        returnMethod: CapitalReturnMethod,
        activePrincipalPaise: Long,
        netRetainedPrincipalPaise: Long,
        linkedAccount: FinancialAccount?,
        totalAllocIntoLinkedAccount: Long
    ): Pair<Long, Long> {
        if (netRetainedPrincipalPaise <= 0L) return 0L to 0L

        val isAppreciatingClass = destType == CapitalDestinationType.INVESTMENT ||
            destType == CapitalDestinationType.BUSINESS ||
            returnMethod == CapitalReturnMethod.VARIABLE_MARKET

        if (!isAppreciatingClass) {
            return netRetainedPrincipalPaise to 0L
        }

        // If the allocation itself has an explicit valuation different from its original active principal, respect it
        if (alloc.currentValuationPaise > 0L && alloc.currentValuationPaise != activePrincipalPaise) {
            val scale = if (activePrincipalPaise > 0L) {
                netRetainedPrincipalPaise.toDouble() / activePrincipalPaise.toDouble()
            } else 1.0
            val scaledVal = BigDecimal.valueOf(alloc.currentValuationPaise.toDouble() * scale)
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
            return scaledVal to (scaledVal - netRetainedPrincipalPaise)
        }

        // Otherwise, if linked to an existing FinancialAccount asset, derive proportional unrealized gain/loss
        if (linkedAccount != null && linkedAccount.manualAsset) {
            val accInvested = when {
                linkedAccount.investedCapitalPaise > 0L -> linkedAccount.investedCapitalPaise
                linkedAccount.openingBalancePaise > 0L -> linkedAccount.openingBalancePaise
                else -> totalAllocIntoLinkedAccount
            }.coerceAtLeast(totalAllocIntoLinkedAccount)
            if (accInvested > 0L) {
                val accGain = linkedAccount.currentBalancePaise - accInvested
                val share = BigDecimal(netRetainedPrincipalPaise).divide(BigDecimal(accInvested), MC)
                val attrGain = BigDecimal(accGain).multiply(share, MC).setScale(0, RoundingMode.HALF_UP).toLong()
                return (netRetainedPrincipalPaise + attrGain).coerceAtLeast(0L) to attrGain
            }
        }

        return netRetainedPrincipalPaise to 0L
    }

    fun computeSimpleInterest(principalPaise: Long, annualRateBps: Long, days: Long): Long {
        if (principalPaise <= 0L || annualRateBps <= 0L || days <= 0L) return 0L
        val p = BigDecimal(principalPaise)
        val r = BigDecimal(annualRateBps).divide(BD_10000, MC)
        val t = BigDecimal(days).divide(BD_365, MC)
        return p.multiply(r, MC).multiply(t, MC).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun computeCompoundInterest(principalPaise: Long, annualRateBps: Long, days: Long, periodsPerYear: Int = 12): Long {
        if (principalPaise <= 0L || annualRateBps <= 0L || days <= 0L) return 0L
        val r = annualRateBps.toDouble() / 10000.0
        val years = days.toDouble() / 365.0
        val factor = (1.0 + r / periodsPerYear.toDouble()).pow(periodsPerYear.toDouble() * years)
        val interest = principalPaise.toDouble() * (factor - 1.0)
        return BigDecimal.valueOf(interest).setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L)
    }

    fun computeProRataBorrowingCost(
        principalSharePaise: Long,
        loanValuation: LoanValuation,
        daysActive: Long
    ): Long {
        if (principalSharePaise <= 0L) return 0L
        val loan = loanValuation.loan
        val interestCost = computeSimpleInterest(principalSharePaise, loan.interestRateBps, daysActive)
        val totalFees = loan.processingFeePaise + loan.otherChargesPaise
        val feeShare = if (totalFees > 0L && loan.originalPrincipalPaise > 0L) {
            BigDecimal(totalFees)
                .multiply(BigDecimal(principalSharePaise), MC)
                .divide(BigDecimal(loan.originalPrincipalPaise), MC)
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
        } else 0L
        return interestCost + feeShare
    }

    private fun computeAnnualizedRoiPercent(
        basePrincipalPaise: Long,
        totalReturnPaise: Long,
        daysActive: Long,
        fallbackRateBps: Long
    ): Float {
        if (basePrincipalPaise <= 0L) return 0f
        if (daysActive <= 0L) {
            return if (totalReturnPaise != 0L) {
                ((totalReturnPaise.toDouble() / basePrincipalPaise.toDouble()) * 100.0).toFloat()
            } else {
                fallbackRateBps / 100f
            }
        }
        val effectiveDays = daysActive.coerceAtLeast(30L) // avoid extreme spikes on 1-day-old allocations
        val ratio = BigDecimal(totalReturnPaise)
            .divide(BigDecimal(basePrincipalPaise), MC)
            .multiply(BD_365.divide(BigDecimal(effectiveDays), MC), MC)
            .multiply(BD_100, MC)
            .setScale(2, RoundingMode.HALF_UP)
            .toFloat()
        return ratio.coerceIn(-999f, 999f)
    }
}
