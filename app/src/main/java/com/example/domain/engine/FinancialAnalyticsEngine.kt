package com.example.domain.engine

import com.example.data.model.BorrowerSummary
import com.example.data.model.CalendarEventItem
import com.example.data.model.CashFlowMonthProjection
import com.example.data.model.DashboardMetrics
import com.example.data.model.DateRangeFilter
import com.example.data.model.DateRangePreset
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialInsight
import com.example.data.model.FinancialReminder
import com.example.data.model.GlobalSearchResults
import com.example.data.model.InsightSeverity
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingStatus
import com.example.data.model.LendingValuation
import com.example.data.model.LoanCalcMethod
import com.example.data.model.LoanStatus
import com.example.data.model.LoanValuation
import com.example.data.model.ReminderType
import com.example.data.model.WhatIfScenarioInput
import com.example.data.model.WhatIfScenarioResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Unified analytics engine computing dashboard KPIs, cash flow forecasts,
 * non-mutating what-if simulations, actionable insights, calendar commitments, and global search.
 */
object FinancialAnalyticsEngine {

    fun computeDashboardMetrics(
        accounts: List<FinancialAccount>,
        borrowerSummaries: List<BorrowerSummary>,
        loanValuations: List<LoanValuation>,
        ledger: List<LedgerTransaction>,
        dateRange: DateRangeFilter,
        nowMillis: Long = System.currentTimeMillis(),
        obligations: List<com.example.data.model.FinancialObligation> = emptyList()
    ): DashboardMetrics {
        val activeAccounts = accounts.filter { !it.archived }
        val totalLiquidity = activeAccounts.filter { !it.manualAsset }.sumOf { it.currentBalancePaise }
        val totalManualAssets = activeAccounts.filter { it.manualAsset }.sumOf { it.currentBalancePaise }

        val allLendings = borrowerSummaries.flatMap { it.lendings }
        val activeLendings = allLendings.filter { it.computedStatus != LendingStatus.WRITTEN_OFF }

        val totalLentPrincipal = activeLendings.sumOf { it.remainingPrincipalPaise }
        val totalReceivable = activeLendings.sumOf { it.totalOutstandingPaise }
        val totalOutstandingInterest = activeLendings.sumOf { it.outstandingInterestPaise }
        val totalInterestEarned = allLendings.sumOf { it.interestReceivedPaise }
        val overdueReceivables = activeLendings
            .filter { it.computedStatus == LendingStatus.OVERDUE }
            .sumOf { it.totalOutstandingPaise }

        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val thirtyDaysOut = FinanceDateUtils.addDays(nowMillis, 30)
        val upcomingReceivables30d = activeLendings
            .filter {
                it.totalOutstandingPaise > 0L &&
                    it.nextExpectedDateMillis in todayStart..thirtyDaysOut
            }
            .sumOf { it.totalOutstandingPaise }

        val upcomingObligations30d = obligations
            .filter {
                val st = com.example.data.model.ObligationStatus.fromRaw(it.status)
                st != com.example.data.model.ObligationStatus.PAID &&
                    st != com.example.data.model.ObligationStatus.CANCELLED &&
                    st != com.example.data.model.ObligationStatus.SKIPPED &&
                    it.dueDateMillis in 1L..thirtyDaysOut
            }
            .sumOf { it.amountPaise }

        val activeLoans = loanValuations.filter {
            LoanStatus.fromRaw(it.loan.status) == LoanStatus.ACTIVE && it.principalOutstandingPaise > 0L
        }
        val totalBorrowedOriginal = loanValuations.sumOf { it.originalPrincipalPaise }
        val totalOutstandingLoans = activeLoans.sumOf { it.principalOutstandingPaise }
        val totalRemainingLoanInterest = activeLoans.sumOf { it.remainingInterestEstimatePaise }
        val totalMonthlyEmi = activeLoans.sumOf { it.currentEmiPaise }
        val totalInterestPaid = loanValuations.sumOf { it.interestPaidPaise }

        val periodTx = ledger.filter { it.dateMillis in dateRange.startMillis..dateRange.endMillis }
        val (yearStart, yearEnd) = FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_YEAR, nowMillis)
        val yearTx = ledger.filter { it.dateMillis in yearStart..yearEnd }
        val (thisMonthStart, thisMonthEnd) = FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_MONTH, nowMillis)
        val thisMonthTx = ledger.filter { it.dateMillis in thisMonthStart..thisMonthEnd }

        // Financial accuracy rules:
        // - Internal transfers (ACCOUNT_TRANSFER) are NEVER counted as income or expense.
        // - EMI payments are NOT double-counted as expense + principal reduction;
        //   only the interest/fee portion counts as cost in net-worth P&L, while full EMI is tracked under EMI outflow.
        val periodIncome = periodTx.sumOf { incomeContribution(it) }
        val periodExpenses = periodTx.sumOf { expenseContribution(it) }
        val yearlyIncome = yearTx.sumOf { incomeContribution(it) }
        val yearlyExpenses = yearTx.sumOf { expenseContribution(it) }
        val thisMonthIncome = thisMonthTx.sumOf { incomeContribution(it) }
        val thisMonthExpenses = thisMonthTx.sumOf { expenseContribution(it) }

        val totalAssets = totalLiquidity + totalManualAssets + totalReceivable
        val totalLiabilities = totalOutstandingLoans
        val netWorth = totalAssets - totalLiabilities

        val expectedMonthlyIncome = estimateRecurringMonthlyIncome(ledger, nowMillis)
        val expectedMonthlyExpenses = estimateRecurringMonthlyExpense(ledger, nowMillis)
        val expectedMonthlyInterestReceipts = activeLendings.sumOf { it.estimatedMonthlyInterestPaise }

        val monthlyBasisIncome = if (thisMonthIncome > 0L) thisMonthIncome else expectedMonthlyIncome
        val monthlyBasisExpenses = if (thisMonthExpenses > 0L) thisMonthExpenses else expectedMonthlyExpenses
        // Monthly savings uses this month's income minus this month's operating expenses & scheduled EMIs
        // (avoids distortion when dashboard filter is switched to THIS_YEAR or LAST_3_MONTHS)
        val monthlySavings = monthlyBasisIncome - monthlyBasisExpenses - totalMonthlyEmi
        val savingsRatePercent = if (monthlyBasisIncome > 0L) {
            ((monthlySavings.toFloat() / monthlyBasisIncome.toFloat()) * 100f).coerceIn(-200f, 100f)
        } else 0f

        val monthlyCoreOutflow = (expectedMonthlyExpenses + totalMonthlyEmi).coerceAtLeast(0L)
        val emergencyFundMonths = if (monthlyCoreOutflow > 0L) {
            (totalLiquidity.toFloat() / monthlyCoreOutflow.toFloat()).coerceIn(0f, 120f)
        } else 0f

        val expectedMonthlyInflow = expectedMonthlyIncome + expectedMonthlyInterestReceipts
        val expectedMonthlyOutflow = expectedMonthlyExpenses + totalMonthlyEmi

        val dti = if (expectedMonthlyIncome > 0L) {
            ((totalMonthlyEmi.toFloat() / expectedMonthlyIncome.toFloat()) * 100f).coerceIn(0f, 999f)
        } else 0f

        val totalEverLent = allLendings.sumOf { it.originalPrincipalPaise }
        val totalPrincipalRecovered = allLendings.sumOf { it.principalRepaidPaise }
        val recoveryPct = if (totalEverLent > 0L) {
            ((totalPrincipalRecovered.toFloat() / totalEverLent.toFloat()) * 100f).coerceIn(0f, 100f)
        } else 0f

        return DashboardMetrics(
            totalLiquidityPaise = totalLiquidity,
            totalManualAssetsPaise = totalManualAssets,
            totalMoneyLentPrincipalPaise = totalLentPrincipal,
            totalReceivablePaise = totalReceivable,
            totalOutstandingInterestReceivablePaise = totalOutstandingInterest,
            totalMoneyBorrowedOriginalPaise = totalBorrowedOriginal,
            totalOutstandingLoansPaise = totalOutstandingLoans,
            totalRemainingLoanInterestPaise = totalRemainingLoanInterest,
            totalMonthlyEmiPaise = totalMonthlyEmi,
            totalInterestEarnedPaise = totalInterestEarned,
            totalInterestPaidPaise = totalInterestPaid,
            periodIncomePaise = periodIncome,
            periodExpensesPaise = periodExpenses,
            yearlyIncomePaise = yearlyIncome,
            yearlyExpensesPaise = yearlyExpenses,
            totalAssetsPaise = totalAssets,
            totalLiabilitiesPaise = totalLiabilities,
            netWorthPaise = netWorth,
            monthlySavingsPaise = monthlySavings,
            savingsRatePercent = savingsRatePercent,
            activeBorrowersCount = borrowerSummaries.count { it.totalOutstandingPaise > 0L },
            overdueReceivablesPaise = overdueReceivables,
            upcomingReceivables30dPaise = upcomingReceivables30d,
            activeLoansCount = activeLoans.size,
            expectedMonthlyInflowPaise = expectedMonthlyInflow,
            expectedMonthlyOutflowPaise = expectedMonthlyOutflow,
            debtToIncomePercent = dti,
            lendingRecoveryPercent = recoveryPct,
            emergencyFundMonths = emergencyFundMonths,
            upcomingObligations30dPaise = upcomingObligations30d
        )
    }

    private fun incomeContribution(tx: LedgerTransaction): Long = when (LedgerTxType.fromRaw(tx.txType)) {
        LedgerTxType.INCOME_RECEIVED, LedgerTxType.INTEREST_RECEIVED -> tx.amountPaise
        LedgerTxType.MONEY_RECEIVED -> tx.interestPortionPaise
        else -> 0L
    }

    private fun expenseContribution(tx: LedgerTransaction): Long = when (LedgerTxType.fromRaw(tx.txType)) {
        LedgerTxType.EXPENSE_PAID, LedgerTxType.FEES_AND_CHARGES, LedgerTxType.INTEREST_PAID -> tx.amountPaise
        LedgerTxType.EMI_PAID -> tx.interestPortionPaise // Never double-count principal repayment as an expense
        else -> 0L
    }

    fun estimateRecurringMonthlyIncome(ledger: List<LedgerTransaction>, nowMillis: Long): Long {
        val recurring = ledger.filter {
            it.recurring && LedgerTxType.fromRaw(it.txType) == LedgerTxType.INCOME_RECEIVED
        }
        if (recurring.isNotEmpty()) {
            return recurring.distinctBy { "${it.category}_${it.amountPaise}" }.sumOf { it.amountPaise }
        }
        val (start3m, end3m) = FinanceDateUtils.rangeForPreset(DateRangePreset.LAST_3_MONTHS, nowMillis)
        val recent = ledger.filter {
            it.dateMillis in start3m..end3m && LedgerTxType.fromRaw(it.txType) == LedgerTxType.INCOME_RECEIVED
        }
        if (recent.isEmpty()) return 0L
        return recent.sumOf { it.amountPaise } / 3L
    }

    fun estimateRecurringMonthlyExpense(ledger: List<LedgerTransaction>, nowMillis: Long): Long {
        val recurring = ledger.filter {
            it.recurring && LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID
        }
        if (recurring.isNotEmpty()) {
            return recurring.distinctBy { "${it.category}_${it.amountPaise}" }.sumOf { it.amountPaise }
        }
        val (start3m, end3m) = FinanceDateUtils.rangeForPreset(DateRangePreset.LAST_3_MONTHS, nowMillis)
        val recent = ledger.filter {
            it.dateMillis in start3m..end3m && LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID
        }
        if (recent.isEmpty()) return 0L
        return recent.sumOf { it.amountPaise } / 3L
    }

    fun generateCashFlowForecast(
        monthsCount: Int,
        startingLiquidityPaise: Long,
        lendings: List<LendingValuation>,
        loans: List<LoanValuation>,
        ledger: List<LedgerTransaction>,
        reminders: List<FinancialReminder>,
        nowMillis: Long = System.currentTimeMillis(),
        obligations: List<com.example.data.model.FinancialObligation> = emptyList()
    ): List<CashFlowMonthProjection> {
        val safeMonths = monthsCount.coerceIn(1, 60)
        val baseMonthlyIncome = estimateRecurringMonthlyIncome(ledger, nowMillis)
        val baseMonthlyExpense = estimateRecurringMonthlyExpense(ledger, nowMillis)

        var runningBalance = startingLiquidityPaise
        val projections = mutableListOf<CashFlowMonthProjection>()
        val baseMonthStart = FinanceDateUtils.startOfMonth(nowMillis)

        val activeObligations = obligations.filter {
            val st = com.example.data.model.ObligationStatus.fromRaw(it.status)
            st != com.example.data.model.ObligationStatus.CANCELLED &&
                st != com.example.data.model.ObligationStatus.SKIPPED &&
                it.category != com.example.data.model.ObligationCategory.LOAN_EMI.name
        }

        for (i in 0 until safeMonths) {
            val monthStart = FinanceDateUtils.addMonths(baseMonthStart, i)
            val monthEnd = FinanceDateUtils.endOfMonth(monthStart)

            // Confirmed scheduled EMIs falling due in this month
            val emiOut = loans.sumOf { lv ->
                lv.schedule.filter { row ->
                    row.dueDateMillis in monthStart..monthEnd &&
                        row.status != EmiScheduleStatus.PAID &&
                        row.status != EmiScheduleStatus.PREPAID
                }.sumOf { it.emiAmountPaise }
            }

            // Confirmed recurring obligations (excluding LOAN_EMI to prevent double counting with loans)
            val obligationsOut = activeObligations.sumOf { ob ->
                val freq = com.example.data.model.ObligationFrequency.fromRaw(ob.frequency)
                when (freq) {
                    com.example.data.model.ObligationFrequency.ONE_TIME ->
                        if (ob.dueDateMillis in monthStart..monthEnd &&
                            ob.status != com.example.data.model.ObligationStatus.PAID.name
                        ) ob.amountPaise else 0L
                    com.example.data.model.ObligationFrequency.MONTHLY -> ob.amountPaise
                    com.example.data.model.ObligationFrequency.QUARTERLY ->
                        if (i % 3 == 0) ob.amountPaise else 0L
                    com.example.data.model.ObligationFrequency.HALF_YEARLY ->
                        if (i % 6 == 0) ob.amountPaise else 0L
                    com.example.data.model.ObligationFrequency.YEARLY ->
                        if (i % 12 == 0) ob.amountPaise else 0L
                }
            }

            // Expected lending repayments + ongoing monthly interest in this month
            val lendingReceipts = lendings
                .filter { it.totalOutstandingPaise > 0L && it.computedStatus != LendingStatus.WRITTEN_OFF }
                .sumOf { lv ->
                    val expectedPrincipalThisMonth = if (lv.nextExpectedDateMillis in monthStart..monthEnd) {
                        lv.remainingPrincipalPaise
                    } else 0L
                    val monthlyInterest = if (lv.nextExpectedDateMillis == 0L || lv.nextExpectedDateMillis >= monthStart) {
                        lv.estimatedMonthlyInterestPaise
                    } else 0L
                    expectedPrincipalThisMonth + monthlyInterest
                }

            val plannedOneTimeOut = reminders
                .filter { !it.completed && it.dueDateMillis in monthStart..monthEnd && it.reminderType == ReminderType.RECURRING_BILL.name }
                .sumOf { it.amountPaise }

            val confirmedOut = emiOut + obligationsOut + plannedOneTimeOut
            // Avoid double-counting tracked obligations on top of estimated expenses if base expense already covers them
            val estimatedVariableExpense = (baseMonthlyExpense - obligationsOut).coerceAtLeast(0L)
            val totalExpense = estimatedVariableExpense + obligationsOut + plannedOneTimeOut
            val netFlow = baseMonthlyIncome + lendingReceipts - totalExpense - emiOut
            runningBalance += netFlow

            projections.add(
                CashFlowMonthProjection(
                    yearMonthLabel = FinanceDateUtils.formatMonthYear(monthStart),
                    monthStartMillis = monthStart,
                    expectedIncomePaise = baseMonthlyIncome,
                    expectedExpensesPaise = totalExpense,
                    emiOutflowPaise = emiOut,
                    expectedReceiptsPaise = lendingReceipts,
                    netMonthlyFlowPaise = netFlow,
                    projectedClosingBalancePaise = runningBalance,
                    confirmedOutflowPaise = confirmedOut,
                    estimatedOutflowPaise = estimatedVariableExpense,
                    confirmedInflowPaise = lendingReceipts,
                    estimatedInflowPaise = baseMonthlyIncome
                )
            )
        }
        return projections
    }

    /**
     * Pure, non-mutating What-If financial simulator.
     * Never writes to Firestore or modifies actual records.
     */
    fun runWhatIfSimulation(
        input: WhatIfScenarioInput,
        startingLiquidityPaise: Long,
        lendings: List<LendingValuation>,
        loans: List<LoanValuation>,
        ledger: List<LedgerTransaction>,
        reminders: List<FinancialReminder>,
        nowMillis: Long = System.currentTimeMillis(),
        obligations: List<com.example.data.model.FinancialObligation> = emptyList()
    ): WhatIfScenarioResult {
        val horizon = input.horizonMonths.coerceIn(3, 36)
        val baseline = generateCashFlowForecast(
            monthsCount = horizon,
            startingLiquidityPaise = startingLiquidityPaise,
            lendings = lendings,
            loans = loans,
            ledger = ledger,
            reminders = reminders,
            nowMillis = nowMillis,
            obligations = obligations
        )

        val baseIncome = estimateRecurringMonthlyIncome(ledger, nowMillis)
        val simIncome = BigDecimal(baseIncome)
            .multiply(BigDecimal.ONE.add(BigDecimal.valueOf(input.salaryChangePercent.toDouble() / 100.0)))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
            .coerceAtLeast(0L)
        val baseExpense = estimateRecurringMonthlyExpense(ledger, nowMillis)
        val simExpense = (baseExpense - input.monthlySavingsIncreasePaise).coerceAtLeast(0L)

        // Prepayment savings
        val prepayLoan = loans.firstOrNull { it.loan.id == input.prepayLoanId }
        val (interestSaved, monthsReduced) = if (prepayLoan != null && input.prepayExtraPaise > 0L) {
            LoanEmiEngine.estimatePrepaymentSavings(prepayLoan, input.prepayExtraPaise)
        } else 0L to 0

        // New simulated loan EMI
        val newLoanEmi = if (input.newLoanAmountPaise > 0L && input.newLoanTenureMonths > 0) {
            LoanEmiEngine.calculateEmiPaise(
                principalPaise = input.newLoanAmountPaise,
                annualRateBps = (input.newLoanRatePercent * 100f).toLong(),
                tenureMonths = input.newLoanTenureMonths,
                method = LoanCalcMethod.REDUCING_BALANCE
            )
        } else 0L

        // Day-0 liquidity adjustments (lending out, prepayment out, planned purchase out, borrower receipt in)
        var runningBalance = startingLiquidityPaise -
            input.newLendingOutflowPaise -
            input.prepayExtraPaise -
            input.oneTimePurchasePaise +
            input.expectedBorrowerReceiptPaise

        val baseMonthStart = FinanceDateUtils.startOfMonth(nowMillis)
        val simulatedProjections = mutableListOf<CashFlowMonthProjection>()

        var latestLoanEndMillis = 0L
        for (lv in loans) {
            if (lv.principalOutstandingPaise > 0L) {
                val adjMonths = if (lv.loan.id == input.prepayLoanId) {
                    (lv.remainingTenureMonths - monthsReduced).coerceAtLeast(0)
                } else lv.remainingTenureMonths
                if (adjMonths > 0) {
                    val end = FinanceDateUtils.addMonths(baseMonthStart, adjMonths)
                    if (end > latestLoanEndMillis) latestLoanEndMillis = end
                }
            }
        }
        if (input.newLoanAmountPaise > 0L && input.newLoanTenureMonths > 0) {
            val newEnd = FinanceDateUtils.addMonths(baseMonthStart, input.newLoanTenureMonths)
            if (newEnd > latestLoanEndMillis) latestLoanEndMillis = newEnd
        }

        // SIP corpus projection assuming conservative 10% p.a. compounding (clearly disclosed)
        val monthlySipRate = 0.10 / 12.0
        var sipCorpus = 0.0

        // Capital deployment arbitrage simulation (non-mutating)
        val deployLoan = loans.firstOrNull { it.loan.id == input.deployFromLoanId }
        val deployHorizonDays = if (horizon % 12 == 0 && horizon > 0) {
            (horizon / 12L) * 365L
        } else {
            ((horizon * 365L) / 12L).coerceAtLeast(30L)
        }
        val deployBorrowRateBps = deployLoan?.loan?.interestRateBps ?: 0L
        val deployReturnRateBps = (input.deployExpectedAnnualReturnPercent * 100f).toLong().coerceIn(0L, 100000L)
        val deployMethod = com.example.data.model.CapitalReturnMethod.fromRaw(input.deployReturnMethod)

        val simBorrowingCostPaise = if (input.deployAmountPaise > 0L && deployBorrowRateBps > 0L) {
            CapitalFlowEngine.computeSimpleInterest(input.deployAmountPaise, deployBorrowRateBps, deployHorizonDays)
        } else 0L

        val simExpectedReturnPaise = if (input.deployAmountPaise > 0L && deployReturnRateBps > 0L) {
            when (deployMethod) {
                com.example.data.model.CapitalReturnMethod.COMPOUND_INTEREST ->
                    CapitalFlowEngine.computeCompoundInterest(input.deployAmountPaise, deployReturnRateBps, deployHorizonDays)
                else ->
                    CapitalFlowEngine.computeSimpleInterest(input.deployAmountPaise, deployReturnRateBps, deployHorizonDays)
            }
        } else 0L

        val simArbitrageNetPaise = simExpectedReturnPaise - simBorrowingCostPaise

        // Investment reallocation simulation (moving capital from lower-yield to target-yield asset)
        val simReallocDeltaPaise = if (input.reallocateAmountPaise > 0L) {
            val currentYield = CapitalFlowEngine.computeSimpleInterest(
                input.reallocateAmountPaise,
                (input.reallocateCurrentReturnPercent * 100f).toLong().coerceAtLeast(0L),
                deployHorizonDays
            )
            val targetYield = CapitalFlowEngine.computeSimpleInterest(
                input.reallocateAmountPaise,
                (input.reallocateTargetReturnPercent * 100f).toLong().coerceAtLeast(0L),
                deployHorizonDays
            )
            targetYield - currentYield
        } else 0L

        // If deploying from own liquidity (not an existing loan), reserve cash outflow up front
        if (input.deployAmountPaise > 0L && deployLoan == null) {
            runningBalance -= input.deployAmountPaise
        }
        val monthlyDeployReturnPaise = if (horizon > 0 && simExpectedReturnPaise > 0L) simExpectedReturnPaise / horizon else 0L

        for (i in 0 until horizon) {
            val monthStart = FinanceDateUtils.addMonths(baseMonthStart, i)
            val monthEnd = FinanceDateUtils.endOfMonth(monthStart)

            var emiOut = loans.sumOf { lv ->
                val effectiveRemaining = if (lv.loan.id == input.prepayLoanId) {
                    (lv.remainingTenureMonths - monthsReduced).coerceAtLeast(0)
                } else lv.remainingTenureMonths
                if (i < effectiveRemaining && lv.principalOutstandingPaise > 0L) {
                    lv.currentEmiPaise
                } else 0L
            }
            if (i < input.newLoanTenureMonths && newLoanEmi > 0L) {
                emiOut += newLoanEmi
            }

            val receipts = lendings
                .filter { it.totalOutstandingPaise > 0L && it.computedStatus != LendingStatus.WRITTEN_OFF }
                .sumOf { lv ->
                    val shiftedExpected = if (lv.record.borrowerId == input.delayBorrowerId && input.delayMonths > 0 && lv.nextExpectedDateMillis > 0L) {
                        FinanceDateUtils.addMonths(lv.nextExpectedDateMillis, input.delayMonths)
                    } else lv.nextExpectedDateMillis

                    val principalIn = if (shiftedExpected in monthStart..monthEnd) {
                        lv.remainingPrincipalPaise
                    } else 0L
                    val interestIn = if (shiftedExpected == 0L || shiftedExpected >= monthStart) {
                        lv.estimatedMonthlyInterestPaise
                    } else 0L
                    principalIn + interestIn
                } + monthlyDeployReturnPaise

            val sipOut = input.monthlyInvestmentSipPaise
            if (sipOut > 0L) {
                sipCorpus = (sipCorpus + sipOut.toDouble()) * (1.0 + monthlySipRate)
            }

            val netFlow = simIncome + receipts - simExpense - emiOut - sipOut
            runningBalance += netFlow

            simulatedProjections.add(
                CashFlowMonthProjection(
                    yearMonthLabel = FinanceDateUtils.formatMonthYear(monthStart),
                    monthStartMillis = monthStart,
                    expectedIncomePaise = simIncome,
                    expectedExpensesPaise = simExpense + sipOut,
                    emiOutflowPaise = emiOut,
                    expectedReceiptsPaise = receipts,
                    netMonthlyFlowPaise = netFlow,
                    projectedClosingBalancePaise = runningBalance,
                    confirmedOutflowPaise = emiOut,
                    estimatedOutflowPaise = simExpense + sipOut,
                    confirmedInflowPaise = receipts,
                    estimatedInflowPaise = simIncome
                )
            )
        }

        val baselineEnd = baseline.lastOrNull()?.projectedClosingBalancePaise ?: startingLiquidityPaise
        val simEnd = simulatedProjections.lastOrNull()?.projectedClosingBalancePaise ?: runningBalance
        val sim6M = simulatedProjections.getOrNull(5)?.projectedClosingBalancePaise ?: simEnd
        val sim12M = simulatedProjections.getOrNull(11)?.projectedClosingBalancePaise ?: simEnd
        val projectedSipLong = sipCorpus.toLong()

        // Net worth delta includes: cash delta + SIP investment corpus + principal prepaid + new lending receivable + deployed principal (if from cash) + reallocation delta - new loan liability
        val deployedAssetOffset = if (input.deployAmountPaise > 0L && deployLoan == null) input.deployAmountPaise else 0L
        val netWorthDelta = (simEnd - baselineEnd) +
            projectedSipLong +
            input.prepayExtraPaise +
            input.newLendingOutflowPaise +
            deployedAssetOffset +
            simReallocDeltaPaise -
            input.newLoanAmountPaise
        val monthlySavingsDelta = (simIncome - baseIncome) + input.monthlySavingsIncreasePaise - newLoanEmi + monthlyDeployReturnPaise

        val assumptions = buildList {
            if (input.deployAmountPaise > 0L) {
                val srcDesc = deployLoan?.let { "${it.loan.loanName} (${IndianCurrencyFormatter.formatBpsAsPercent(it.loan.interestRateBps)})" }
                    ?: "Available Cash Liquidity"
                add("Deploying ${IndianCurrencyFormatter.formatPaise(input.deployAmountPaise)} from $srcDesc into ${input.deployDestinationLabel} at ${"%.1f".format(input.deployExpectedAnnualReturnPercent)}% p.a. (${deployMethod.label}) over ${horizon}m.")
                add("Projected returns are estimates and carry market/borrower default risk; loan EMI commitments remain fixed regardless of investment performance.")
            }
            if (input.reallocateAmountPaise > 0L) {
                add("Reallocating ${IndianCurrencyFormatter.formatPaise(input.reallocateAmountPaise)} from ${"%.1f".format(input.reallocateCurrentReturnPercent)}% to ${"%.1f".format(input.reallocateTargetReturnPercent)}% p.a. ignores exit loads, taxes, and market volatility.")
            }
            if (input.monthlyInvestmentSipPaise > 0L) {
                add("SIP corpus assumes 10.0% p.a. monthly compounding; actual market returns vary.")
            }
            if (input.prepayExtraPaise > 0L) {
                add("Prepayment savings assume reducing-balance recalculation with zero foreclosure penalty.")
            }
        }

        val goalImpact = when {
            simEnd < 0L -> "Warning: Cash liquidity turns negative (${IndianCurrencyFormatter.formatPaise(simEnd)}) in this scenario."
            input.deployAmountPaise > 0L && deployLoan != null -> {
                if (simArbitrageNetPaise >= 0L) {
                    "Positive arbitrage spread: expected returns exceed borrowing cost by ~${IndianCurrencyFormatter.formatPaise(simArbitrageNetPaise)} over ${horizon}m."
                } else {
                    "Negative arbitrage warning: borrowing cost exceeds expected return by ~${IndianCurrencyFormatter.formatPaise(-simArbitrageNetPaise)} over ${horizon}m."
                }
            }
            monthlySavingsDelta > 0L && projectedSipLong > 0L ->
                "Boosts monthly surplus by ${IndianCurrencyFormatter.formatPaise(monthlySavingsDelta)} and builds ~${IndianCurrencyFormatter.formatPaise(projectedSipLong)} in SIP investments (10% p.a. est.)."
            monthlySavingsDelta > 0L ->
                "Improves monthly savings capacity by ${IndianCurrencyFormatter.formatPaise(monthlySavingsDelta)}/mo, accelerating goal timelines."
            monthlySavingsDelta < 0L ->
                "Reduces monthly surplus by ${IndianCurrencyFormatter.formatPaise(-monthlySavingsDelta)}/mo; review goal target dates."
            input.oneTimePurchasePaise > 0L ->
                "One-time purchase reduces liquid cushion by ${IndianCurrencyFormatter.formatPaise(input.oneTimePurchasePaise)}."
            else -> "Neutral impact on your baseline monthly savings trajectory."
        }

        val freeDateLabel = if (latestLoanEndMillis == 0L) "Debt Free Now"
        else FinanceDateUtils.formatMonthYear(latestLoanEndMillis)

        return WhatIfScenarioResult(
            baselineEndBalancePaise = baselineEnd,
            simulatedEndBalancePaise = simEnd,
            balanceDeltaPaise = simEnd - baselineEnd,
            simulated6MonthBalancePaise = sim6M,
            simulated12MonthBalancePaise = sim12M,
            interestSavedByPrepaymentPaise = interestSaved,
            newLoanEstimatedEmiPaise = newLoanEmi,
            allLoansFreeDateLabel = freeDateLabel,
            simulatedMonthlyProjections = simulatedProjections,
            simulatedNetWorthDeltaPaise = netWorthDelta,
            simulatedMonthlySavingsDeltaPaise = monthlySavingsDelta,
            projectedInvestmentCorpusPaise = projectedSipLong,
            goalImpactSummary = goalImpact,
            simulatedBorrowingCostPaise = simBorrowingCostPaise,
            simulatedExpectedReturnPaise = simExpectedReturnPaise,
            simulatedArbitrageNetPaise = simArbitrageNetPaise,
            simulatedReallocationDeltaPaise = simReallocDeltaPaise,
            scenarioAssumptions = assumptions
        )
    }

    fun generateSmartInsights(
        metrics: DashboardMetrics,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        nowMillis: Long = System.currentTimeMillis(),
        capitalSummary: com.example.data.model.CapitalFlowDashboardSummary? = null
    ): List<FinancialInsight> {
        val insights = mutableListOf<FinancialInsight>()

        if (capitalSummary != null && capitalSummary.unallocatedLoanCapitalPaise > 0L) {
            insights.add(
                FinancialInsight(
                    id = "unallocated_loan_capital",
                    title = "Unallocated Loan Proceeds",
                    message = "${IndianCurrencyFormatter.formatPaise(capitalSummary.unallocatedLoanCapitalPaise)} of active borrowed loan capital is not yet mapped to a utilization destination.",
                    assumption = "Map loan proceeds in Capital Flow to track borrowing cost against business, lending, or investment returns.",
                    severity = InsightSeverity.INFO
                )
            )
        }

        if (capitalSummary != null) {
            val negArb = capitalSummary.loanAnalyses
                .filter { it.allocatedPaise > 0L && it.netArbitrageTotalPaise < 0L }
                .minByOrNull { it.netArbitrageTotalPaise }
            if (negArb != null) {
                insights.add(
                    FinancialInsight(
                        id = "negative_loan_arbitrage",
                        title = "Borrowing Cost Exceeding Returns",
                        message = "${negArb.loanValuation.loan.loanName} has incurred ${IndianCurrencyFormatter.formatPaise(negArb.totalBorrowingCostToDatePaise)} in cost vs. ${IndianCurrencyFormatter.formatPaise(negArb.totalCombinedReturnPaise)} in combined returns.",
                        assumption = "Compares interest paid/accrued plus fees against realized, accrued, and unrealized returns from linked allocations.",
                        severity = InsightSeverity.WARNING
                    )
                )
            }
        }

        if (metrics.totalReceivablePaise > 0L) {
            insights.add(
                FinancialInsight(
                    id = "receivables_total",
                    title = "Personal Receivables Summary",
                    message = "You have ${IndianCurrencyFormatter.formatPaise(metrics.totalReceivablePaise)} in outstanding personal receivables across ${metrics.activeBorrowersCount} borrower(s).",
                    assumption = "Includes remaining principal plus accrued unpaid interest as of today; excludes written-off records.",
                    severity = InsightSeverity.INFO
                )
            )
        }

        if (metrics.overdueReceivablesPaise > 0L) {
            insights.add(
                FinancialInsight(
                    id = "overdue_receivables",
                    title = "Overdue Repayments Attention",
                    message = "${IndianCurrencyFormatter.formatPaise(metrics.overdueReceivablesPaise)} in borrower repayments is currently overdue.",
                    assumption = "Calculated from lending records whose expected repayment date has passed with an unpaid balance.",
                    severity = InsightSeverity.ALERT
                )
            )
        }

        val topBorrower = borrowers.maxByOrNull { it.totalOutstandingPaise }
        if (topBorrower != null && topBorrower.totalOutstandingPaise > 0L && metrics.totalReceivablePaise > 0L) {
            val share = ((topBorrower.totalOutstandingPaise.toDouble() / metrics.totalReceivablePaise.toDouble()) * 100.0).toInt()
            if (borrowers.count { it.totalOutstandingPaise > 0L } >= 2 && share >= 35) {
                insights.add(
                    FinancialInsight(
                        id = "borrower_concentration",
                        title = "Borrower Concentration Risk",
                        message = "${topBorrower.borrower.name} accounts for $share% (${IndianCurrencyFormatter.formatPaise(topBorrower.totalOutstandingPaise)}) of your total receivables.",
                        assumption = "Based on remaining principal plus outstanding interest across all active borrowers.",
                        severity = InsightSeverity.WARNING
                    )
                )
            }
        }

        val tenDaysOut = FinanceDateUtils.addDays(nowMillis, 10)
        val dueSoonEmis = loans.flatMap { lv ->
            lv.schedule.filter {
                it.dueDateMillis in FinanceDateUtils.startOfDay(nowMillis)..tenDaysOut &&
                    (it.status == EmiScheduleStatus.UPCOMING || it.status == EmiScheduleStatus.DUE_TODAY)
            }
        }
        if (dueSoonEmis.isNotEmpty()) {
            val sumDue = dueSoonEmis.sumOf { it.emiAmountPaise }
            insights.add(
                FinancialInsight(
                    id = "emis_due_10d",
                    title = "Upcoming EMI Commitments",
                    message = "${dueSoonEmis.size} EMI payment(s) totaling ${IndianCurrencyFormatter.formatPaise(sumDue)} are due within the next 10 days.",
                    assumption = "Derived from unpaid rows in your active loan amortization schedules.",
                    severity = InsightSeverity.WARNING
                )
            )
        }

        if (metrics.totalMonthlyEmiPaise > 0L) {
            insights.add(
                FinancialInsight(
                    id = "monthly_emi_burden",
                    title = "Monthly EMI Obligation",
                    message = "You are scheduled to pay ${IndianCurrencyFormatter.formatPaise(metrics.totalMonthlyEmiPaise)}/month in EMIs across ${metrics.activeLoansCount} active loan(s).",
                    assumption = "Assumes current EMI amounts remain unchanged until each loan matures.",
                    severity = InsightSeverity.INFO
                )
            )
        }

        val highestRateLoan = loans
            .filter { it.principalOutstandingPaise > 0L && it.loan.interestRateBps >= 1000L }
            .maxByOrNull { it.loan.interestRateBps }
        if (highestRateLoan != null) {
            val samplePrepay = (highestRateLoan.principalOutstandingPaise / 10L).coerceAtLeast(1_000_000L)
                .coerceAtMost(highestRateLoan.principalOutstandingPaise)
            val (saved, monthsSaved) = LoanEmiEngine.estimatePrepaymentSavings(highestRateLoan, samplePrepay)
            if (saved > 0L) {
                insights.add(
                    FinancialInsight(
                        id = "prepayment_opportunity",
                        title = "Prepayment Interest Savings",
                        message = "Prepaying ${IndianCurrencyFormatter.formatPaise(samplePrepay)} on ${highestRateLoan.loan.loanName} (${IndianCurrencyFormatter.formatBpsAsPercent(highestRateLoan.loan.interestRateBps)}) could save ~${IndianCurrencyFormatter.formatPaise(saved)} in interest and $monthsSaved month(s).",
                        assumption = "Assumes reducing-balance amortization with unchanged EMI amount and zero prepayment penalty.",
                        severity = InsightSeverity.POSITIVE
                    )
                )
            }
        }

        return insights
    }

    fun buildCalendarEvents(
        loans: List<LoanValuation>,
        lendings: List<LendingValuation>,
        customReminders: List<FinancialReminder>,
        defaultLeadDays: Int,
        nowMillis: Long = System.currentTimeMillis(),
        obligations: List<com.example.data.model.FinancialObligation> = emptyList()
    ): List<CalendarEventItem> {
        val events = mutableListOf<CalendarEventItem>()
        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val ninetyDaysOut = FinanceDateUtils.addDays(nowMillis, 90)

        for (lv in loans) {
            if (lv.principalOutstandingPaise <= 0L) continue
            lv.schedule
                .filter {
                    it.status != EmiScheduleStatus.PAID &&
                        it.status != EmiScheduleStatus.PREPAID &&
                        it.dueDateMillis <= ninetyDaysOut
                }
                .take(4)
                .forEach { row ->
                    events.add(
                        CalendarEventItem(
                            id = "emi_${lv.loan.id}_${row.emiNumber}",
                            title = "${lv.loan.loanName} · EMI #${row.emiNumber}",
                            subtitle = "${lv.loan.lenderName} · ${row.status.label}",
                            dueDateMillis = row.dueDateMillis,
                            amountPaise = row.emiAmountPaise,
                            isInflow = false,
                            type = ReminderType.EMI_DUE,
                            isOverdue = row.dueDateMillis < todayStart,
                            leadDays = defaultLeadDays,
                            relatedEntityId = lv.loan.id
                        )
                    )
                }
        }

        for (lv in lendings) {
            if (lv.totalOutstandingPaise <= 0L || lv.computedStatus == LendingStatus.WRITTEN_OFF) continue
            if (lv.nextExpectedDateMillis > 0L && lv.nextExpectedDateMillis <= ninetyDaysOut) {
                events.add(
                    CalendarEventItem(
                        id = "lnd_${lv.record.id}",
                        title = "Repayment from ${lv.record.borrowerName}",
                        subtitle = "Principal ${IndianCurrencyFormatter.formatPaise(lv.remainingPrincipalPaise)} + Interest ${IndianCurrencyFormatter.formatPaise(lv.outstandingInterestPaise)}",
                        dueDateMillis = lv.nextExpectedDateMillis,
                        amountPaise = lv.totalOutstandingPaise,
                        isInflow = true,
                        type = ReminderType.REPAYMENT_EXPECTED,
                        isOverdue = lv.nextExpectedDateMillis < todayStart,
                        leadDays = defaultLeadDays,
                        personName = lv.record.borrowerName,
                        relatedEntityId = lv.record.borrowerId
                    )
                )
            }
        }

        for (ob in obligations) {
            val st = com.example.data.model.ObligationStatus.fromRaw(ob.status)
            if (st == com.example.data.model.ObligationStatus.CANCELLED || st == com.example.data.model.ObligationStatus.SKIPPED) continue
            if (ob.dueDateMillis in 1L..ninetyDaysOut) {
                events.add(
                    CalendarEventItem(
                        id = "obl_${ob.id}",
                        title = ob.name,
                        subtitle = "${com.example.data.model.ObligationCategory.fromRaw(ob.category).label} · ${st.label}",
                        dueDateMillis = ob.dueDateMillis,
                        amountPaise = ob.amountPaise,
                        isInflow = false,
                        type = ReminderType.RECURRING_BILL,
                        isOverdue = st != com.example.data.model.ObligationStatus.PAID && ob.dueDateMillis < todayStart,
                        leadDays = ob.leadDays.toInt(),
                        relatedEntityId = ob.id,
                        completed = st == com.example.data.model.ObligationStatus.PAID
                    )
                )
            }
        }

        for (rem in customReminders) {
            events.add(
                CalendarEventItem(
                    id = rem.id,
                    title = rem.title,
                    subtitle = rem.notes?.takeIf { it.isNotBlank() } ?: ReminderType.fromRaw(rem.reminderType).label,
                    dueDateMillis = rem.dueDateMillis,
                    amountPaise = rem.amountPaise,
                    isInflow = rem.reminderType == ReminderType.REPAYMENT_EXPECTED.name || rem.reminderType == ReminderType.INTEREST_COLLECTION.name,
                    type = ReminderType.fromRaw(rem.reminderType),
                    isOverdue = !rem.completed && rem.dueDateMillis < todayStart,
                    leadDays = rem.leadDays.toInt(),
                    personName = rem.relatedPersonName,
                    relatedEntityId = rem.relatedEntityId,
                    completed = rem.completed,
                    isCustomReminder = true
                )
            )
        }

        return events.sortedBy { it.dueDateMillis }
    }

    fun performGlobalSearch(
        query: String,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        ledger: List<LedgerTransaction>,
        accounts: List<FinancialAccount>,
        obligations: List<com.example.data.model.FinancialObligation> = emptyList(),
        documents: List<com.example.data.model.FinancialDocument> = emptyList(),
        activityEvents: List<com.example.data.model.UnifiedActivityEvent> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): GlobalSearchResults {
        val raw = query.trim().lowercase(Locale.ENGLISH)
        if (raw.isEmpty()) return GlobalSearchResults()

        // Natural-language time-window extraction (e.g., "last 6 months", "last 3 months", "this month", "overdue")
        val timeCutoffMillis: Long? = when {
            raw.contains("last 6 month") || raw.contains("6 months") -> FinanceDateUtils.addMonths(nowMillis, -6)
            raw.contains("last 3 month") || raw.contains("3 months") -> FinanceDateUtils.addMonths(nowMillis, -3)
            raw.contains("last month") -> FinanceDateUtils.rangeForPreset(DateRangePreset.LAST_MONTH, nowMillis).first
            raw.contains("this month") -> FinanceDateUtils.startOfMonth(nowMillis)
            raw.contains("this year") -> FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_YEAR, nowMillis).first
            else -> null
        }

        val stopWords = setOf(
            "find", "all", "show", "me", "payments", "payment", "made", "to", "from", "in",
            "the", "this", "last", "past", "ago", "since", "over", "recent",
            "months", "month", "year", "my", "for", "of", "on", "with", "about", "6", "3"
        )
        val tokens = raw.split(Regex("\\s+")).filter { it.length >= 2 && it !in stopWords }
        val effectiveTokens = if (tokens.isNotEmpty()) tokens else listOf(raw)

        fun matchesText(vararg fields: String?): Boolean {
            val joined = fields.filterNotNull().joinToString(" ").lowercase(Locale.ENGLISH)
            if (joined.contains(raw)) return true
            return effectiveTokens.all { joined.contains(it) }
        }

        val matchedBorrowers = borrowers.filter { b ->
            matchesText(b.borrower.name, b.borrower.phone, b.borrower.notes, b.overallStatus.label) ||
                b.lendings.any { matchesText(it.record.notes) }
        }
        val matchedLoans = loans.filter { l ->
            matchesText(l.loan.loanName, l.loan.lenderName, l.loan.category, l.loan.notes)
        }
        val matchedTx = ledger.filter { tx ->
            (timeCutoffMillis == null || tx.dateMillis >= timeCutoffMillis) &&
                matchesText(tx.category, tx.txType, tx.paymentMethod, tx.relatedEntityName, tx.notes, tx.referenceId)
        }
        val matchedAccounts = accounts.filter { acc ->
            matchesText(acc.name, acc.accountType, acc.maskedAccountNumber, acc.notes)
        }
        val matchedObligations = obligations.filter { ob ->
            matchesText(ob.name, ob.category, ob.status, ob.frequency, ob.notes)
        }
        val matchedDocuments = documents.filter { doc ->
            matchesText(doc.title, doc.docType, doc.extractedCounterparty, doc.extractedCategory, doc.extractedSummary, doc.notes)
        }
        val matchedEvents = activityEvents.filter { ev ->
            (timeCutoffMillis == null || ev.timestampMillis >= timeCutoffMillis) &&
                matchesText(ev.title, ev.subtitle, ev.category, ev.counterpartyName, ev.statusLabel, ev.eventType.label, ev.notes)
        }
        val matchedReports = com.example.data.model.ReportType.entries.filter { r ->
            matchesText(r.title, r.subtitle)
        }

        val hint = if (timeCutoffMillis != null) {
            "Filtered to activity since ${FinanceDateUtils.formatDate(timeCutoffMillis)}"
        } else null

        return GlobalSearchResults(
            borrowers = matchedBorrowers,
            loans = matchedLoans,
            transactions = matchedTx,
            accounts = matchedAccounts,
            obligations = matchedObligations,
            documents = matchedDocuments,
            activityEvents = matchedEvents.take(25),
            matchingReports = matchedReports,
            semanticHint = hint
        )
    }
}
