package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ArthaAiService
import com.example.data.firebase.FinanceRepository
import com.example.data.firebase.PinSecurityHelper
import com.example.data.model.AccountType
import com.example.data.model.AiChatMessage
import com.example.data.model.AuditLogEntry
import com.example.data.model.BorrowerProfile
import com.example.data.model.BorrowerSummary
import com.example.data.model.BriefingActionTarget
import com.example.data.model.BriefingItem
import com.example.data.model.CalendarEventItem
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalFlowDashboardSummary
import com.example.data.model.CapitalReturnEvent
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.CashFlowMonthProjection
import com.example.data.model.CategoryGroupType
import com.example.data.model.CategoryRule
import com.example.data.model.DailyBriefing
import com.example.data.model.DashboardMetrics
import com.example.data.model.DateRangeFilter
import com.example.data.model.DateRangePreset
import com.example.data.model.DetectedRecurringPayment
import com.example.data.model.DocumentExtractionDraft
import com.example.data.model.DocumentReviewStatus
import com.example.data.model.DocumentType
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.EmiPaymentType
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialDocument
import com.example.data.model.FinancialGoal
import com.example.data.model.FinancialInsight
import com.example.data.model.FinancialObligation
import com.example.data.model.FinancialReminder
import com.example.data.model.GlobalSearchResults
import com.example.data.model.GoalFeasibilityAssessment
import com.example.data.model.HealthMetricExplanation
import com.example.data.model.InsightSeverity
import com.example.data.model.LedgerTransaction
import com.example.data.model.LendingRecord
import com.example.data.model.LendingPortfolioIntelligence
import com.example.data.model.LendingValuation
import com.example.data.model.LoanRecord
import com.example.data.model.LoanValuation
import com.example.data.model.ObligationCategory
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationStatus
import com.example.data.model.ProactiveAlert
import com.example.data.model.RepaymentRecord
import com.example.data.model.ScenarioHorizonSummary
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsRecordingMode
import com.example.data.model.SmsReviewMetrics
import com.example.data.model.SmsReviewStatus
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SpendingIntelligence
import com.example.data.model.SuggestedCategoryRule
import com.example.data.model.UnifiedActivityEvent
import com.example.data.model.UserProfile
import com.example.data.model.WhatIfScenarioInput
import com.example.data.model.WhatIfScenarioResult
import com.example.data.sms.RawSmsMessage
import com.example.data.sms.SmsInboxReader
import com.example.domain.engine.CapitalFlowEngine
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.FinancialIntelligenceEngine
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.domain.engine.LendingInterestEngine
import com.example.domain.engine.LoanEmiEngine
import com.example.domain.engine.SmsTransactionEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class AiAssistantUiState(
    val messages: List<AiChatMessage> = emptyList(),
    val streamingText: String = "",
    val isGenerating: Boolean = false,
    val errorMessage: String? = null
)

data class DocumentExtractionUiState(
    val isExtracting: Boolean = false,
    val draft: DocumentExtractionDraft? = null,
    val errorMessage: String? = null
)

data class FinanceUiState(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val userProfile: UserProfile? = null,
    val accounts: List<FinancialAccount> = emptyList(),
    val borrowers: List<BorrowerProfile> = emptyList(),
    val lendings: List<LendingRecord> = emptyList(),
    val repayments: List<RepaymentRecord> = emptyList(),
    val loans: List<LoanRecord> = emptyList(),
    val emiPayments: List<EmiPaymentRecord> = emptyList(),
    val ledger: List<LedgerTransaction> = emptyList(),
    val goals: List<FinancialGoal> = emptyList(),
    val reminders: List<FinancialReminder> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val obligations: List<FinancialObligation> = emptyList(),
    val categoryRules: List<CategoryRule> = emptyList(),
    val documents: List<FinancialDocument> = emptyList(),
    val dateRange: DateRangeFilter = DateRangeFilter(
        preset = DateRangePreset.THIS_MONTH,
        startMillis = FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_MONTH).first,
        endMillis = FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_MONTH).second
    ),
    val forecastMonths: Int = 12,
    val borrowerSummaries: List<BorrowerSummary> = emptyList(),
    val lendingValuations: List<LendingValuation> = emptyList(),
    val loanValuations: List<LoanValuation> = emptyList(),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val cashFlowForecast: List<CashFlowMonthProjection> = emptyList(),
    val scenarioForecasts: List<ScenarioHorizonSummary> = emptyList(),
    val insights: List<FinancialInsight> = emptyList(),
    val calendarEvents: List<CalendarEventItem> = emptyList(),
    val whatIfInput: WhatIfScenarioInput = WhatIfScenarioInput(),
    val whatIfResult: WhatIfScenarioResult? = null,
    val searchQuery: String = "",
    val searchResults: GlobalSearchResults = GlobalSearchResults(),
    val unifiedActivity: List<UnifiedActivityEvent> = emptyList(),
    val dailyBriefing: DailyBriefing? = null,
    val spendingIntelligence: SpendingIntelligence = SpendingIntelligence(),
    val detectedRecurring: List<DetectedRecurringPayment> = emptyList(),
    val lendingIntelligence: LendingPortfolioIntelligence = LendingPortfolioIntelligence(),
    val goalFeasibility: List<GoalFeasibilityAssessment> = emptyList(),
    val proactiveAlerts: List<ProactiveAlert> = emptyList(),
    val healthExplanations: List<HealthMetricExplanation> = emptyList(),
    val capitalAllocations: List<CapitalAllocation> = emptyList(),
    val capitalReturns: List<CapitalReturnEvent> = emptyList(),
    val capitalFlowSummary: CapitalFlowDashboardSummary = CapitalFlowDashboardSummary(),
    val userCategories: List<FinanceCategory> = emptyList(),
    val effectiveCategories: List<FinanceCategory> = emptyList(),
    val smsCandidates: List<SmsTransactionCandidate> = emptyList(),
    val smsReviewMetrics: SmsReviewMetrics = SmsReviewMetrics(),
    val isSmsScanning: Boolean = false
)

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val currentUserId: String,
    private val aiService: ArthaAiService = ArthaAiService()
) : ViewModel() {

    private val _dateRange = MutableStateFlow(
        FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_MONTH).let { (s, e) ->
            DateRangeFilter(DateRangePreset.THIS_MONTH, s, e)
        }
    )
    private val _forecastMonths = MutableStateFlow(12)
    private val _whatIfInput = MutableStateFlow(WhatIfScenarioInput())
    private val _searchQuery = MutableStateFlow("")
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()
    private var lastActiveMillis: Long = System.currentTimeMillis()
    private var initialLockApplied = false

    private val _streamError = MutableStateFlow<String?>(null)
    private val _dismissedRecurringIds = MutableStateFlow<Set<String>>(emptySet())

    private val _aiState = MutableStateFlow(AiAssistantUiState())
    val aiState: StateFlow<AiAssistantUiState> = _aiState.asStateFlow()

    private val _docExtractionState = MutableStateFlow(DocumentExtractionUiState())
    val docExtractionState: StateFlow<DocumentExtractionUiState> = _docExtractionState.asStateFlow()

    private val _semanticSearchParsing = MutableStateFlow(false)
    val semanticSearchParsing: StateFlow<Boolean> = _semanticSearchParsing.asStateFlow()

    private val _semanticSearchNote = MutableStateFlow<String?>(null)
    val semanticSearchNote: StateFlow<String?> = _semanticSearchNote.asStateFlow()

    private val _isSmsScanning = MutableStateFlow(false)

    private fun <T> Flow<T>.safeStream(defaultValue: T, label: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Stream error ($label)", root)
            _streamError.value = root.message ?: "Unable to sync $label"
            emit(defaultValue)
        }

    private data class CoreDataBundle(
        val profile: UserProfile?,
        val accounts: List<FinancialAccount>,
        val borrowers: List<BorrowerProfile>,
        val lendings: List<LendingRecord>,
        val repayments: List<RepaymentRecord>
    )

    private data class SecondaryDataBundle(
        val loans: List<LoanRecord>,
        val emiPayments: List<EmiPaymentRecord>,
        val ledger: List<LedgerTransaction>,
        val goals: List<FinancialGoal>,
        val reminders: List<FinancialReminder>
    )

    private data class IntelligenceDataBundle(
        val auditLogs: List<AuditLogEntry>,
        val obligations: List<FinancialObligation>,
        val categoryRules: List<CategoryRule>,
        val documents: List<FinancialDocument>,
        val dismissedRecurringIds: Set<String>
    )

    private data class ControlStateBundle(
        val dateRange: DateRangeFilter,
        val forecastMonths: Int,
        val whatIf: WhatIfScenarioInput,
        val searchQuery: String,
        val streamError: String?
    )

    private val coreBundleFlow = combine(
        repository.observeUserProfile(currentUserId).safeStream(null, "profile"),
        repository.observeAccounts(currentUserId).safeStream(emptyList(), "accounts"),
        repository.observeBorrowers(currentUserId).safeStream(emptyList(), "borrowers"),
        repository.observeLendings(currentUserId).safeStream(emptyList(), "lendings"),
        repository.observeRepayments(currentUserId).safeStream(emptyList(), "repayments")
    ) { profile, accounts, borrowers, lendings, repayments ->
        if (!initialLockApplied && profile != null) {
            initialLockApplied = true
            if (profile.appLockEnabled && !profile.pinHash.isNullOrBlank()) {
                _isAppLocked.value = true
            }
        }
        CoreDataBundle(profile, accounts, borrowers, lendings, repayments)
    }

    private val secondaryBundleFlow = combine(
        repository.observeLoans(currentUserId).safeStream(emptyList(), "loans"),
        repository.observeEmiPayments(currentUserId).safeStream(emptyList(), "emiPayments"),
        repository.observeLedger(currentUserId).safeStream(emptyList(), "ledger"),
        repository.observeGoals(currentUserId).safeStream(emptyList(), "goals"),
        repository.observeReminders(currentUserId).safeStream(emptyList(), "reminders")
    ) { loans, emis, ledger, goals, reminders ->
        SecondaryDataBundle(loans, emis, ledger, goals, reminders)
    }

    private val intelligenceBundleFlow = combine(
        repository.observeAuditLogs(currentUserId).safeStream(emptyList(), "auditLogs"),
        repository.observeObligations(currentUserId).safeStream(emptyList(), "obligations"),
        repository.observeCategoryRules(currentUserId).safeStream(emptyList(), "categoryRules"),
        repository.observeDocuments(currentUserId).safeStream(emptyList(), "documents"),
        _dismissedRecurringIds
    ) { audits, obligations, rules, docs, dismissed ->
        IntelligenceDataBundle(audits, obligations, rules, docs, dismissed)
    }

    private val controlBundleFlow = combine(
        _dateRange,
        _forecastMonths,
        _whatIfInput,
        _searchQuery,
        _streamError
    ) { range, months, whatIf, query, err ->
        ControlStateBundle(range, months, whatIf, query, err)
    }

    private data class ExtendedDataBundle(
        val allocations: List<CapitalAllocation>,
        val returnEvents: List<CapitalReturnEvent>,
        val userCategories: List<FinanceCategory>,
        val smsCandidates: List<SmsTransactionCandidate>,
        val isSmsScanning: Boolean
    )

    private val extendedBundleFlow = combine(
        repository.observeCapitalAllocations(currentUserId).safeStream(emptyList(), "capitalAllocations"),
        repository.observeCapitalReturns(currentUserId).safeStream(emptyList(), "capitalReturns"),
        repository.observeCategories(currentUserId).safeStream(emptyList(), "categories"),
        repository.observeSmsCandidates(currentUserId).safeStream(emptyList(), "smsCandidates"),
        _isSmsScanning
    ) { allocations, returnEvents, categories, smsCandidates, scanning ->
        ExtendedDataBundle(allocations, returnEvents, categories, smsCandidates, scanning)
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        coreBundleFlow,
        secondaryBundleFlow,
        controlBundleFlow,
        intelligenceBundleFlow,
        extendedBundleFlow
    ) { core, secondary, ctrl, intel, ext ->
        val now = System.currentTimeMillis()
        val borrowerSummaries = LendingInterestEngine.summarizeBorrowers(
            borrowers = core.borrowers,
            lendings = core.lendings,
            repayments = core.repayments,
            asOfDateMillis = now
        )
        val lendingValuations = borrowerSummaries.flatMap { it.lendings }
        val loanValuations = secondary.loans.map { loan ->
            LoanEmiEngine.evaluateLoan(loan, secondary.emiPayments, now)
        }.sortedByDescending { it.principalOutstandingPaise }

        val metrics = FinancialAnalyticsEngine.computeDashboardMetrics(
            accounts = core.accounts,
            borrowerSummaries = borrowerSummaries,
            loanValuations = loanValuations,
            ledger = secondary.ledger,
            dateRange = ctrl.dateRange,
            nowMillis = now,
            obligations = intel.obligations
        )

        val forecast = FinancialAnalyticsEngine.generateCashFlowForecast(
            monthsCount = ctrl.forecastMonths,
            startingLiquidityPaise = metrics.totalLiquidityPaise,
            lendings = lendingValuations,
            loans = loanValuations,
            ledger = secondary.ledger,
            reminders = secondary.reminders,
            nowMillis = now,
            obligations = intel.obligations
        )

        val scenarioForecasts = FinancialIntelligenceEngine.computeScenarioForecasts(
            startingLiquidityPaise = metrics.totalLiquidityPaise,
            lendings = lendingValuations,
            loans = loanValuations,
            ledger = secondary.ledger,
            reminders = secondary.reminders,
            obligations = intel.obligations,
            nowMillis = now
        )

        val whatIfResult = FinancialAnalyticsEngine.runWhatIfSimulation(
            input = ctrl.whatIf,
            startingLiquidityPaise = metrics.totalLiquidityPaise,
            lendings = lendingValuations,
            loans = loanValuations,
            ledger = secondary.ledger,
            reminders = secondary.reminders,
            nowMillis = now,
            obligations = intel.obligations
        )

        val capitalFlowSummary = CapitalFlowEngine.buildDashboardSummary(
            metrics = metrics,
            accounts = core.accounts,
            loanValuations = loanValuations,
            lendingValuations = lendingValuations,
            allocations = ext.allocations,
            returnEvents = ext.returnEvents,
            asOfMillis = now
        )

        val effectiveCategories = SmsTransactionEngine.mergeCategories(ext.userCategories, currentUserId)
        val smsReviewMetrics = SmsTransactionEngine.computeReviewMetrics(ext.smsCandidates, intel.categoryRules)

        val insights = FinancialAnalyticsEngine.generateSmartInsights(
            metrics = metrics,
            borrowers = borrowerSummaries,
            loans = loanValuations,
            nowMillis = now,
            capitalSummary = capitalFlowSummary
        )

        val defaultLead = (core.profile?.reminderLeadDays ?: 3L).toInt()
        val calendarEvents = FinancialAnalyticsEngine.buildCalendarEvents(
            loans = loanValuations,
            lendings = lendingValuations,
            customReminders = secondary.reminders,
            defaultLeadDays = defaultLead,
            nowMillis = now,
            obligations = intel.obligations
        )

        val unifiedActivity = FinancialIntelligenceEngine.buildUnifiedActivityTimeline(
            ledger = secondary.ledger,
            accounts = core.accounts,
            obligations = intel.obligations,
            loans = loanValuations,
            nowMillis = now
        )

        val spendingIntel = FinancialIntelligenceEngine.computeSpendingIntelligence(
            ledger = secondary.ledger,
            nowMillis = now
        )

        val detectedRecurring = FinancialIntelligenceEngine.detectRecurringExpenses(
            ledger = secondary.ledger,
            existingObligations = intel.obligations,
            dismissedIds = intel.dismissedRecurringIds,
            nowMillis = now
        )

        val lendingIntel = FinancialIntelligenceEngine.computeLendingPortfolioIntelligence(
            borrowers = borrowerSummaries,
            repayments = core.repayments,
            nowMillis = now
        )

        val goalFeasibility = FinancialIntelligenceEngine.computeGoalFeasibility(
            goals = secondary.goals,
            metrics = metrics,
            nowMillis = now
        )

        val lowBalanceThreshold = core.profile?.lowBalanceAlertPaise ?: 1_000_000L
        val baseDailyBriefing = FinancialIntelligenceEngine.buildDailyBriefing(
            userDisplayName = core.profile?.displayName,
            metrics = metrics,
            borrowers = borrowerSummaries,
            loans = loanValuations,
            obligations = intel.obligations,
            spending = spendingIntel,
            lowBalanceThresholdPaise = lowBalanceThreshold,
            nowMillis = now
        )
        val dailyBriefing = if (smsReviewMetrics.awaitingReviewCount > 0) {
            val smsBriefItem = BriefingItem(
                id = "sms_pending_review",
                title = "${smsReviewMetrics.awaitingReviewCount} SMS transaction(s) awaiting review",
                detail = if (smsReviewMetrics.unrecognizedAccountCount > 0) {
                    "${smsReviewMetrics.unrecognizedAccountCount} need account confirmation before posting to your ledger."
                } else {
                    "Approve or edit categories in the Review Center to keep your ledger up to date."
                },
                severity = InsightSeverity.INFO,
                target = BriefingActionTarget.SMS_REVIEW,
                actionLabel = "Review SMS"
            )
            baseDailyBriefing.copy(items = listOf(smsBriefItem) + baseDailyBriefing.items)
        } else {
            baseDailyBriefing
        }

        val baseProactiveAlerts = FinancialIntelligenceEngine.generateProactiveAlerts(
            metrics = metrics,
            borrowers = borrowerSummaries,
            loans = loanValuations,
            obligations = intel.obligations,
            spending = spendingIntel,
            lowBalanceThresholdPaise = lowBalanceThreshold,
            nowMillis = now
        )
        val proactiveAlerts = if (smsReviewMetrics.awaitingReviewCount > 0) {
            listOf(
                ProactiveAlert(
                    id = "alert_sms_review",
                    title = "${smsReviewMetrics.awaitingReviewCount} Detected SMS Transaction(s)",
                    message = "Review, confirm accounts, or refine categories before posting to your balances.",
                    severity = InsightSeverity.INFO,
                    target = BriefingActionTarget.SMS_REVIEW,
                    actionLabel = "Open Review Center"
                )
            ) + baseProactiveAlerts
        } else {
            baseProactiveAlerts
        }

        val healthExplanations = FinancialIntelligenceEngine.buildHealthMetricExplanations(metrics)

        val searchResults = FinancialAnalyticsEngine.performGlobalSearch(
            query = ctrl.searchQuery,
            borrowers = borrowerSummaries,
            loans = loanValuations,
            ledger = secondary.ledger,
            accounts = core.accounts,
            obligations = intel.obligations,
            documents = intel.documents,
            activityEvents = unifiedActivity,
            nowMillis = now
        )

        FinanceUiState(
            loading = false,
            errorMessage = ctrl.streamError,
            userProfile = core.profile,
            accounts = core.accounts,
            borrowers = core.borrowers,
            lendings = core.lendings,
            repayments = core.repayments,
            loans = secondary.loans,
            emiPayments = secondary.emiPayments,
            ledger = secondary.ledger,
            goals = secondary.goals,
            reminders = secondary.reminders,
            auditLogs = intel.auditLogs,
            obligations = intel.obligations,
            categoryRules = intel.categoryRules,
            documents = intel.documents,
            dateRange = ctrl.dateRange,
            forecastMonths = ctrl.forecastMonths,
            borrowerSummaries = borrowerSummaries,
            lendingValuations = lendingValuations,
            loanValuations = loanValuations,
            metrics = metrics,
            cashFlowForecast = forecast,
            scenarioForecasts = scenarioForecasts,
            insights = insights,
            calendarEvents = calendarEvents,
            whatIfInput = ctrl.whatIf,
            whatIfResult = whatIfResult,
            searchQuery = ctrl.searchQuery,
            searchResults = searchResults,
            unifiedActivity = unifiedActivity,
            dailyBriefing = dailyBriefing,
            spendingIntelligence = spendingIntel,
            detectedRecurring = detectedRecurring,
            lendingIntelligence = lendingIntel,
            goalFeasibility = goalFeasibility,
            proactiveAlerts = proactiveAlerts,
            healthExplanations = healthExplanations,
            capitalAllocations = ext.allocations,
            capitalReturns = ext.returnEvents,
            capitalFlowSummary = capitalFlowSummary,
            userCategories = ext.userCategories,
            effectiveCategories = effectiveCategories,
            smsCandidates = ext.smsCandidates,
            smsReviewMetrics = smsReviewMetrics,
            isSmsScanning = ext.isSmsScanning
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FinanceUiState(loading = true)
    )

    init {
        viewModelScope.launch {
            repository.ensureUserProfileExists()
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectDateRangePreset(preset: DateRangePreset) {
        val (s, e) = FinanceDateUtils.rangeForPreset(preset)
        _dateRange.value = DateRangeFilter(preset, s, e)
    }

    fun selectCustomDateRange(startMillis: Long, endMillis: Long) {
        val s = minOf(startMillis, endMillis)
        val e = maxOf(startMillis, endMillis)
        _dateRange.value = DateRangeFilter(DateRangePreset.CUSTOM, FinanceDateUtils.startOfDay(s), FinanceDateUtils.endOfDay(e))
    }

    fun setForecastMonths(months: Int) {
        _forecastMonths.value = months.coerceIn(1, 60)
    }

    fun updateWhatIf(transform: (WhatIfScenarioInput) -> WhatIfScenarioInput) {
        _whatIfInput.value = transform(_whatIfInput.value)
    }

    fun resetWhatIf() {
        _whatIfInput.value = WhatIfScenarioInput()
    }

    fun updateSearchQuery(q: String) {
        _searchQuery.value = q
    }

    // ---- Session Timeout & PIN Lock ----

    fun onAppBackgrounded() {
        lastActiveMillis = System.currentTimeMillis()
    }

    fun onAppResumed() {
        val profile = uiState.value.userProfile ?: return
        if (!profile.appLockEnabled || profile.pinHash.isNullOrBlank()) return
        val elapsedMinutes = (System.currentTimeMillis() - lastActiveMillis) / 60_000L
        if (elapsedMinutes >= profile.sessionTimeoutMinutes) {
            _isAppLocked.value = true
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val profile = uiState.value.userProfile ?: return false
        val ok = PinSecurityHelper.verifyPin(pin, profile.pinHash, profile.pinSalt)
        if (ok) {
            _isAppLocked.value = false
            lastActiveMillis = System.currentTimeMillis()
        }
        return ok
    }

    fun lockNow() {
        val profile = uiState.value.userProfile
        if (profile?.appLockEnabled == true && !profile.pinHash.isNullOrBlank()) {
            _isAppLocked.value = true
        }
    }

    // ---- Mutations ----

    fun configurePinLock(pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            _snackbarMessage.value = "PIN must be exactly 4 digits"
            return
        }
        viewModelScope.launch {
            val salt = PinSecurityHelper.generateSalt()
            val hash = PinSecurityHelper.hashPin(pin, salt)
            repository.updateUserSettings(appLockEnabled = true, pinHash = hash, pinSalt = salt)
                .onSuccess { _snackbarMessage.value = "App PIN lock enabled" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save PIN" }
        }
    }

    fun disablePinLock() {
        viewModelScope.launch {
            repository.updateUserSettings(appLockEnabled = false)
                .onSuccess {
                    _isAppLocked.value = false
                    _snackbarMessage.value = "App PIN lock disabled"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update setting" }
        }
    }

    fun updateSettings(themeMode: String? = null, timeoutMinutes: Long? = null, leadDays: Long? = null) {
        viewModelScope.launch {
            repository.updateUserSettings(
                themeMode = themeMode,
                sessionTimeoutMinutes = timeoutMinutes,
                reminderLeadDays = leadDays
            ).onSuccess {
                _snackbarMessage.value = "Preferences saved"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save preferences"
            }
        }
    }

    fun addAccount(
        name: String,
        accountType: AccountType,
        openingBalancePaise: Long,
        rawAccountNumber: String?,
        notes: String?,
        investedCapitalPaise: Long = 0L,
        fundingSourceLabel: String? = null
    ) {
        viewModelScope.launch {
            repository.addAccount(
                name = name,
                accountType = accountType,
                openingBalancePaise = openingBalancePaise,
                rawAccountNumber = rawAccountNumber,
                notes = notes,
                investedCapitalPaise = investedCapitalPaise,
                fundingSourceLabel = fundingSourceLabel
            )
                .onSuccess { _snackbarMessage.value = "Account added" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not add account" }
        }
    }

    fun updateAccountValuation(accountId: String, newBalancePaise: Long, dateMillis: Long, notes: String?) {
        viewModelScope.launch {
            repository.updateAccountValuation(accountId, newBalancePaise, dateMillis, notes)
                .onSuccess { _snackbarMessage.value = "Valuation updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed" }
        }
    }

    fun recordTransfer(from: FinancialAccount, to: FinancialAccount, amountPaise: Long, dateMillis: Long, notes: String?) {
        viewModelScope.launch {
            repository.recordAccountTransfer(from, to, amountPaise, dateMillis, notes)
                .onSuccess { _snackbarMessage.value = "Internal transfer recorded" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Transfer failed" }
        }
    }

    fun addLending(
        existingBorrowerId: String?,
        borrowerName: String,
        borrowerPhone: String?,
        principalPaise: Long,
        lendingDateMillis: Long,
        paymentMethod: String,
        sourceAccountId: String?,
        fundedFromLoanId: String? = null,
        fundedFromLoanName: String? = null,
        interestApplicable: Boolean,
        interestRateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compoundingFrequency: String,
        repaymentType: String,
        expectedRepaymentDateMillis: Long,
        repaymentFrequency: String,
        notes: String?,
        attachmentUri: String?
    ) {
        viewModelScope.launch {
            repository.addLendingRecord(
                existingBorrowerId = existingBorrowerId,
                borrowerName = borrowerName,
                borrowerPhone = borrowerPhone,
                principalPaise = principalPaise,
                lendingDateMillis = lendingDateMillis,
                paymentMethod = paymentMethod,
                sourceAccountId = sourceAccountId,
                interestApplicable = interestApplicable,
                interestRateBps = interestRateBps,
                ratePeriod = ratePeriod,
                interestType = interestType,
                fixedInterestPaise = fixedInterestPaise,
                compoundingFrequency = compoundingFrequency,
                repaymentType = repaymentType,
                expectedRepaymentDateMillis = expectedRepaymentDateMillis,
                repaymentFrequency = repaymentFrequency,
                notes = notes,
                attachmentUri = attachmentUri,
                fundedFromLoanId = fundedFromLoanId,
                fundedFromLoanName = fundedFromLoanName
            ).onSuccess {
                _snackbarMessage.value = if (!fundedFromLoanName.isNullOrBlank()) {
                    "Lending saved & linked to $fundedFromLoanName"
                } else {
                    "Lending record saved"
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save lending record"
            }
        }
    }

    fun linkTransactionAsRefund(refundTx: LedgerTransaction, originalExpense: LedgerTransaction) {
        viewModelScope.launch {
            repository.linkTransactionAsRefund(refundTx, originalExpense)
                .onSuccess { _snackbarMessage.value = "Linked refund to earlier purchase" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not link refund" }
        }
    }

    fun recordRepayment(
        lending: LendingRecord,
        amountPaise: Long,
        principalAllocatedPaise: Long,
        interestAllocatedPaise: Long,
        allocationType: String,
        repaymentDateMillis: Long,
        paymentMethod: String,
        targetAccountId: String?,
        referenceId: String?,
        notes: String?,
        attachmentUri: String?
    ) {
        viewModelScope.launch {
            repository.recordRepayment(
                lending, amountPaise, principalAllocatedPaise, interestAllocatedPaise,
                allocationType, repaymentDateMillis, paymentMethod, targetAccountId,
                referenceId, notes, attachmentUri
            ).onSuccess {
                _snackbarMessage.value = "Repayment recorded"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to record repayment"
            }
        }
    }

    fun updateLendingTerms(
        lending: LendingRecord,
        effectiveFromMillis: Long,
        interestApplicable: Boolean,
        interestRateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compoundingFrequency: String,
        reason: String
    ) {
        viewModelScope.launch {
            repository.updateLendingTermsWithHistory(
                lending, effectiveFromMillis, interestApplicable, interestRateBps,
                ratePeriod, interestType, fixedInterestPaise, compoundingFrequency, reason
            ).onSuccess {
                _snackbarMessage.value = "Interest terms updated (history preserved)"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update terms"
            }
        }
    }

    fun overrideLendingStatus(lending: LendingRecord, status: String?, reason: String) {
        viewModelScope.launch {
            repository.overrideLendingStatus(lending, status, reason)
                .onSuccess { _snackbarMessage.value = "Status updated with audit record" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Status update failed" }
        }
    }

    fun addLoan(
        loanName: String,
        lenderName: String,
        category: String,
        originalPrincipalPaise: Long,
        disbursementDateMillis: Long,
        interestRateBps: Long,
        interestRateType: String,
        calculationMethod: String,
        tenureMonths: Long,
        emiAmountPaise: Long,
        emiStartDateMillis: Long,
        emiDueDay: Long,
        processingFeePaise: Long,
        otherChargesPaise: Long,
        paymentAccountId: String?,
        creditDisbursementToAccount: Boolean,
        notes: String?,
        attachmentUri: String?
    ) {
        viewModelScope.launch {
            repository.addLoanRecord(
                loanName, lenderName, category, originalPrincipalPaise, disbursementDateMillis,
                interestRateBps, interestRateType, calculationMethod, tenureMonths, emiAmountPaise,
                emiStartDateMillis, emiDueDay, processingFeePaise, otherChargesPaise,
                paymentAccountId, creditDisbursementToAccount, notes, attachmentUri
            ).onSuccess {
                _snackbarMessage.value = "Loan added & EMI schedule generated"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to add loan"
            }
        }
    }

    fun recordEmiPayment(
        loan: LoanRecord,
        emiNumber: Long,
        paymentType: EmiPaymentType,
        paymentDateMillis: Long,
        amountPaidPaise: Long,
        principalComponentPaise: Long,
        interestComponentPaise: Long,
        lateFeePaise: Long,
        paymentMethod: String,
        accountId: String?,
        notes: String?,
        closeLoanAfter: Boolean = false
    ) {
        viewModelScope.launch {
            repository.recordEmiPayment(
                loan, emiNumber, paymentType, paymentDateMillis, amountPaidPaise,
                principalComponentPaise, interestComponentPaise, lateFeePaise,
                paymentMethod, accountId, notes, closeLoanAfter
            ).onSuccess {
                _snackbarMessage.value = "${paymentType.label} recorded"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to record EMI payment"
            }
        }
    }

    fun modifyLoanTerms(loan: LoanRecord, newRateBps: Long, newEmiPaise: Long, newDueDay: Long, reason: String) {
        viewModelScope.launch {
            repository.modifyLoanTerms(loan, newRateBps, newEmiPaise, newDueDay, reason)
                .onSuccess { _snackbarMessage.value = "Loan terms updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update loan" }
        }
    }

    fun addIncomeOrExpense(
        isIncome: Boolean,
        amountPaise: Long,
        category: String,
        dateMillis: Long,
        paymentMethod: String,
        accountId: String?,
        recurring: Boolean,
        recurringDay: Long,
        notes: String?,
        attachmentUri: String?
    ) {
        viewModelScope.launch {
            repository.addIncomeOrExpense(
                isIncome, amountPaise, category, dateMillis, paymentMethod,
                accountId, recurring, recurringDay, notes, attachmentUri
            ).onSuccess {
                _snackbarMessage.value = if (isIncome) "Income recorded" else "Expense recorded"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to record transaction"
            }
        }
    }

    fun deleteLedgerTransaction(tx: LedgerTransaction) {
        viewModelScope.launch {
            repository.deleteLedgerTransaction(tx)
                .onSuccess { _snackbarMessage.value = "Transaction deleted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun addGoal(title: String, category: String, targetPaise: Long, currentPaise: Long, targetDateMillis: Long, notes: String?) {
        viewModelScope.launch {
            repository.addGoal(title, category, targetPaise, currentPaise, targetDateMillis, notes)
                .onSuccess { _snackbarMessage.value = "Financial goal created" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create goal" }
        }
    }

    fun updateGoalProgress(goalId: String, newCurrentPaise: Long) {
        viewModelScope.launch {
            repository.updateGoalProgress(goalId, newCurrentPaise)
                .onSuccess { _snackbarMessage.value = "Goal progress updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update goal" }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(goalId)
                .onSuccess { _snackbarMessage.value = "Goal removed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove goal" }
        }
    }

    fun addReminder(
        title: String,
        reminderType: String,
        dueDateMillis: Long,
        amountPaise: Long,
        leadDays: Long,
        personName: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            repository.addReminder(title, reminderType, dueDateMillis, amountPaise, leadDays, personName, notes)
                .onSuccess { _snackbarMessage.value = "Reminder scheduled" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save reminder" }
        }
    }

    fun toggleReminder(reminderId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(reminderId, completed)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update reminder" }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            repository.deleteReminder(reminderId)
                .onSuccess { _snackbarMessage.value = "Reminder deleted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    // ---- AI Preferences & Controls ----

    fun updateAiPreferences(
        aiEnabled: Boolean? = null,
        disclosureAccepted: Boolean? = null,
        lowBalanceAlertPaise: Long? = null,
        notificationsEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateUserSettings(
                aiAssistantEnabled = aiEnabled,
                aiDataDisclosureAccepted = disclosureAccepted,
                lowBalanceAlertPaise = lowBalanceAlertPaise,
                notificationsEnabled = notificationsEnabled
            ).onSuccess {
                _snackbarMessage.value = "Intelligence preferences updated"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update preferences"
            }
        }
    }

    // ---- Obligations & Bills ----

    fun addObligation(
        name: String,
        category: ObligationCategory,
        amountPaise: Long,
        estimatedAmount: Boolean,
        dueDateMillis: Long,
        frequency: ObligationFrequency,
        paymentAccountId: String?,
        leadDays: Long,
        autoDetected: Boolean = false,
        notes: String? = null
    ) {
        viewModelScope.launch {
            repository.addObligation(
                name, category, amountPaise, estimatedAmount, dueDateMillis,
                frequency, paymentAccountId, leadDays, autoDetected, notes
            ).onSuccess {
                _snackbarMessage.value = "Obligation added"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to add obligation"
            }
        }
    }

    fun confirmObligationPaid(
        obligation: FinancialObligation,
        paidAmountPaise: Long,
        paidDateMillis: Long,
        accountId: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            repository.confirmObligationPaid(obligation, paidAmountPaise, paidDateMillis, accountId, notes)
                .onSuccess { _snackbarMessage.value = "Payment confirmed & logged to ledger" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Confirmation failed" }
        }
    }

    fun updateObligationStatus(obligationId: String, status: ObligationStatus) {
        viewModelScope.launch {
            repository.updateObligationStatus(obligationId, status)
                .onSuccess { _snackbarMessage.value = "Obligation marked ${status.label}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed" }
        }
    }

    fun deleteObligation(obligationId: String) {
        viewModelScope.launch {
            repository.deleteObligation(obligationId)
                .onSuccess { _snackbarMessage.value = "Obligation removed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Remove failed" }
        }
    }

    fun dismissDetectedRecurring(id: String) {
        _dismissedRecurringIds.value = _dismissedRecurringIds.value + id
    }

    fun confirmDetectedRecurringAsObligation(item: DetectedRecurringPayment, accountId: String?) {
        val freq = when (item.frequencyLabel) {
            "Quarterly" -> ObligationFrequency.QUARTERLY
            else -> ObligationFrequency.MONTHLY
        }
        addObligation(
            name = item.title,
            category = item.suggestedObligationCategory,
            amountPaise = item.estimatedAmountPaise,
            estimatedAmount = true,
            dueDateMillis = item.nextExpectedDateMillis,
            frequency = freq,
            paymentAccountId = accountId,
            leadDays = 3L,
            autoDetected = true,
            notes = "Confirmed from detected ${item.frequencyLabel.lowercase()} spending pattern (${item.occurrenceCount} occurrences)"
        )
    }

    // ---- Category Learning Rules ----

    fun suggestCategory(text: String, isIncome: Boolean): String? {
        return FinancialIntelligenceEngine.suggestCategoryForText(
            text = text,
            direction = if (isIncome) "INCOME" else "EXPENSE",
            learnedRules = uiState.value.categoryRules
        )
    }

    fun saveCategoryRule(keyword: String, category: String, isIncome: Boolean) {
        val direction = if (isIncome) "INCOME" else "EXPENSE"
        val cleanKw = keyword.trim().lowercase()
        val existing = uiState.value.categoryRules.firstOrNull {
            it.keyword.equals(cleanKw, ignoreCase = true) && it.txDirection == direction
        }
        viewModelScope.launch {
            repository.saveCategoryRule(
                keyword = cleanKw,
                category = category,
                txDirection = direction,
                existingRuleId = existing?.id,
                existingMatchCount = existing?.matchCount ?: 0L
            ).onSuccess {
                _snackbarMessage.value = "Learned rule: \"$cleanKw\" → $category"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not save rule"
            }
        }
    }

    fun deleteCategoryRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteCategoryRule(ruleId)
                .onSuccess { _snackbarMessage.value = "Category rule removed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Remove failed" }
        }
    }

    // ---- AI Financial Assistant (Firebase AI Logic) ----

    fun sendAiMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _aiState.value.isGenerating) return

        val profile = uiState.value.userProfile
        if (profile != null && !profile.aiAssistantEnabled) {
            _aiState.value = _aiState.value.copy(
                errorMessage = "Artha AI Assistant is turned off in Settings. Enable it to ask questions."
            )
            return
        }

        val userMsg = AiChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            isUser = true,
            text = trimmed
        )
        val priorHistory = _aiState.value.messages
        _aiState.value = _aiState.value.copy(
            messages = priorHistory + userMsg,
            streamingText = "",
            isGenerating = true,
            errorMessage = null
        )

        val snapshotState = uiState.value
        val minimizedSnapshot = aiService.buildMinimizedSnapshot(
            metrics = snapshotState.metrics,
            accounts = snapshotState.accounts,
            borrowers = snapshotState.borrowerSummaries,
            loans = snapshotState.loanValuations,
            obligations = snapshotState.obligations,
            goals = snapshotState.goals,
            spending = snapshotState.spendingIntelligence,
            lendingIntel = snapshotState.lendingIntelligence,
            scenarioForecasts = snapshotState.scenarioForecasts,
            capitalFlow = snapshotState.capitalFlowSummary,
            detectedRecurring = snapshotState.detectedRecurring,
            ledger = snapshotState.ledger
        )

        viewModelScope.launch {
            try {
                var latestRaw = ""
                aiService.streamFinancialChat(
                    userPrompt = trimmed,
                    history = priorHistory,
                    minimizedSnapshot = minimizedSnapshot
                ).collect { accumulated ->
                    latestRaw = accumulated
                    val (cleanBody, _) = aiService.extractFollowUps(accumulated)
                    _aiState.value = _aiState.value.copy(streamingText = cleanBody)
                }
                val (finalBody, followUps) = aiService.extractFollowUps(latestRaw)
                val assistantMsg = AiChatMessage(
                    id = "a_${UUID.randomUUID().toString().take(8)}",
                    isUser = false,
                    text = finalBody,
                    followUpSuggestions = followUps,
                    groundedSnapshotNote = "Grounded in your verified ledger as of ${FinanceDateUtils.formatDate(System.currentTimeMillis())}"
                )
                _aiState.value = _aiState.value.copy(
                    messages = _aiState.value.messages + assistantMsg,
                    streamingText = "",
                    isGenerating = false,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiState.value = _aiState.value.copy(
                    streamingText = "",
                    isGenerating = false,
                    errorMessage = e.localizedMessage ?: "Artha AI could not answer right now. Please try again."
                )
            }
        }
    }

    fun clearAiChat() {
        _aiState.value = AiAssistantUiState()
    }

    // ---- Financial Document Intelligence (Multimodal Gemini + User Confirmation Gate) ----

    fun analyzeDocument(
        context: Context,
        fileUri: Uri?,
        mimeType: String?,
        docTypeHint: DocumentType,
        notesOrText: String
    ) {
        val profile = uiState.value.userProfile
        if (profile != null && !profile.aiAssistantEnabled) {
            _docExtractionState.value = DocumentExtractionUiState(
                errorMessage = "Enable Artha AI in Settings to run automated document extraction, or save documents manually."
            )
            return
        }
        viewModelScope.launch {
            _docExtractionState.value = DocumentExtractionUiState(isExtracting = true)
            try {
                val draft = aiService.extractDocumentMetadata(
                    context = context,
                    fileUri = fileUri,
                    mimeType = mimeType,
                    docTypeHint = docTypeHint,
                    optionalNoteOrText = notesOrText
                )
                _docExtractionState.value = DocumentExtractionUiState(
                    isExtracting = false,
                    draft = draft
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document extraction error", e)
                _docExtractionState.value = DocumentExtractionUiState(
                    isExtracting = false,
                    errorMessage = e.localizedMessage ?: "Unable to extract document fields."
                )
            }
        }
    }

    fun clearDocumentDraft() {
        _docExtractionState.value = DocumentExtractionUiState()
    }

    /**
     * Explicit user confirmation gate for AI-extracted documents.
     * Can save document only, OR also create a confirmed Expense or Obligation linked to the document.
     */
    fun confirmAndSaveDocument(
        draft: DocumentExtractionDraft,
        actionMode: String, // "ARCHIVE_ONLY", "CREATE_EXPENSE", "CREATE_OBLIGATION"
        accountId: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            var linkedType: String? = null
            var linkedId: String? = null

            when (actionMode) {
                "CREATE_EXPENSE" -> {
                    if (draft.amountPaise > 0L) {
                        val res = repository.addIncomeOrExpense(
                            isIncome = false,
                            amountPaise = draft.amountPaise,
                            category = draft.category.ifBlank { "Other" },
                            dateMillis = draft.dateMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            paymentMethod = "UPI",
                            accountId = accountId,
                            recurring = false,
                            recurringDay = 0L,
                            notes = "From document '${draft.title}': ${draft.counterparty}".trim(),
                            attachmentUri = draft.fileUri
                        )
                        res.onSuccess { txId ->
                            linkedType = "LEDGER"
                            linkedId = txId
                        }
                    }
                }
                "CREATE_OBLIGATION" -> {
                    val obCat = when (draft.docType) {
                        DocumentType.CREDIT_CARD_STATEMENT -> ObligationCategory.CREDIT_CARD
                        DocumentType.INSURANCE -> ObligationCategory.INSURANCE
                        DocumentType.LOAN_AGREEMENT -> ObligationCategory.LOAN_EMI
                        else -> ObligationCategory.OTHER
                    }
                    val res = repository.addObligation(
                        name = draft.title.ifBlank { draft.counterparty.ifBlank { "Extracted Bill" } },
                        category = obCat,
                        amountPaise = if (draft.emiPaise > 0L) draft.emiPaise else draft.amountPaise,
                        estimatedAmount = false,
                        dueDateMillis = draft.dueDateMillis.takeIf { it > 0L } ?: FinanceDateUtils.addDays(System.currentTimeMillis(), 7),
                        frequency = ObligationFrequency.MONTHLY,
                        paymentAccountId = accountId,
                        leadDays = 3L,
                        autoDetected = true,
                        notes = draft.summary.ifBlank { notes }
                    )
                    res.onSuccess { obId ->
                        linkedType = "OBLIGATION"
                        linkedId = obId
                    }
                }
            }

            repository.saveFinancialDocument(
                title = draft.title,
                docType = draft.docType.name,
                fileUri = draft.fileUri,
                mimeType = draft.mimeType,
                extractedSummary = draft.summary,
                extractedAmountPaise = draft.amountPaise,
                extractedDateMillis = draft.dateMillis,
                extractedDueDateMillis = draft.dueDateMillis,
                extractedRateBps = draft.interestRateBps,
                extractedEmiPaise = draft.emiPaise,
                extractedCounterparty = draft.counterparty.ifBlank { null },
                extractedCategory = draft.category.ifBlank { null },
                reviewStatus = DocumentReviewStatus.CONFIRMED,
                linkedEntityType = linkedType,
                linkedEntityId = linkedId,
                notes = notes
            ).onSuccess { docId ->
                if (actionMode != "ARCHIVE_ONLY") {
                    repository.logAiAuditEvent(
                        action = "AI_DOCUMENT_CONFIRMED",
                        entityType = linkedType ?: "DOCUMENT",
                        entityId = linkedId ?: docId,
                        summary = "User confirmed AI extraction from '${draft.title}' (${IndianCurrencyFormatter.formatPaise(draft.amountPaise)}) -> $actionMode"
                    )
                }
                _docExtractionState.value = DocumentExtractionUiState()
                _snackbarMessage.value = "Document saved & verified"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save document"
            }
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            repository.deleteDocument(docId)
                .onSuccess { _snackbarMessage.value = "Document removed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    // ---- AI-Assisted Natural Language Search ----

    fun runSemanticSearchAssist(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 4) return
        val profile = uiState.value.userProfile
        if (profile != null && !profile.aiAssistantEnabled) return
        viewModelScope.launch {
            _semanticSearchParsing.value = true
            _semanticSearchNote.value = null
            try {
                val (keywords, days, intent) = aiService.understandSearchQuery(trimmed)
                val refined = buildString {
                    append(keywords.joinToString(" "))
                    if (days in 1..40) append(" this month")
                    else if (days in 41..120) append(" last 3 months")
                    else if (days in 121..210) append(" last 6 months")
                }.trim()
                if (refined.isNotBlank()) {
                    _searchQuery.value = refined
                }
                _semanticSearchNote.value = intent.ifBlank { "Parsed query into: $refined" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Semantic search parse failed", e)
                _semanticSearchNote.value = e.localizedMessage ?: "Using instant keyword search."
            } finally {
                _semanticSearchParsing.value = false
            }
        }
    }

    // ---- Capital Flow, Fund Lineage & Borrowed vs. Returns Mutations ----

    fun addCapitalAllocation(
        sourceType: CapitalSourceType,
        sourceId: String,
        sourceName: String,
        parentAllocation: CapitalAllocation? = null,
        destinationType: CapitalDestinationType,
        destinationEntityId: String? = null,
        destinationName: String,
        amountPaise: Long,
        returnMethod: CapitalReturnMethod,
        expectedReturnRateBps: Long = 0L,
        fixedExpectedReturnPaise: Long = 0L,
        allocationDateMillis: Long = System.currentTimeMillis(),
        purpose: String = "",
        notes: String? = null,
        moveCashFromAccount: FinancialAccount? = null,
        moveCashToAccount: FinancialAccount? = null
    ) {
        viewModelScope.launch {
            repository.addCapitalAllocation(
                sourceType = sourceType,
                sourceId = sourceId,
                sourceName = sourceName,
                parentAllocation = parentAllocation,
                destinationType = destinationType,
                destinationEntityId = destinationEntityId,
                destinationName = destinationName,
                amountPaise = amountPaise,
                returnMethod = returnMethod,
                expectedReturnRateBps = expectedReturnRateBps,
                fixedExpectedReturnPaise = fixedExpectedReturnPaise,
                allocationDateMillis = allocationDateMillis,
                purpose = purpose,
                notes = notes,
                moveCashFromAccount = moveCashFromAccount,
                moveCashToAccount = moveCashToAccount
            ).onSuccess {
                _snackbarMessage.value = "Capital allocated to $destinationName"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to allocate capital"
            }
        }
    }

    fun recordCapitalReturnEvent(
        allocation: CapitalAllocation,
        eventType: CapitalReturnEventType,
        amountPaise: Long,
        principalPortionPaise: Long = 0L,
        returnPortionPaise: Long = 0L,
        newValuationPaise: Long? = null,
        eventDateMillis: Long = System.currentTimeMillis(),
        targetAccount: FinancialAccount? = null,
        targetLoan: LoanRecord? = null,
        reinvestDestType: CapitalDestinationType? = null,
        reinvestDestName: String? = null,
        reinvestExpectedRateBps: Long = 0L,
        notes: String? = null
    ) {
        val loanVal = targetLoan?.let { tl -> uiState.value.loanValuations.firstOrNull { it.loan.id == tl.id } }
        val nextEmi = (loanVal?.paidEmisCount ?: 0) + 1L
        val nextRow = loanVal?.schedule?.firstOrNull { it.emiNumber == nextEmi.toInt() }
        val emiInterest = nextRow?.interestComponentPaise?.coerceAtMost(amountPaise) ?: 0L
        val emiPrincipal = (amountPaise - emiInterest).coerceAtLeast(0L)

        viewModelScope.launch {
            repository.recordCapitalReturnEvent(
                allocation = allocation,
                eventType = eventType,
                amountPaise = amountPaise,
                principalPortionPaise = principalPortionPaise,
                returnPortionPaise = returnPortionPaise,
                newValuationPaise = newValuationPaise,
                eventDateMillis = eventDateMillis,
                targetAccount = targetAccount,
                targetLoan = targetLoan,
                nextEmiNumber = nextEmi,
                emiPrincipalSplitPaise = emiPrincipal,
                emiInterestSplitPaise = emiInterest,
                reinvestDestType = reinvestDestType,
                reinvestDestName = reinvestDestName,
                reinvestExpectedRateBps = reinvestExpectedRateBps,
                notes = notes
            ).onSuccess {
                _snackbarMessage.value = "${eventType.label} recorded"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to record capital event"
            }
        }
    }

    fun deleteCapitalAllocation(allocationId: String) {
        viewModelScope.launch {
            repository.deleteCapitalAllocation(allocationId)
                .onSuccess { _snackbarMessage.value = "Capital allocation removed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    // ---- SMS Auto-Tracking & Flexible Category Management ----

    fun updateSmsPreferences(
        monitoringEnabled: Boolean? = null,
        recordingMode: SmsRecordingMode? = null,
        preserveEvidence: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateUserSettings(
                smsMonitoringEnabled = monitoringEnabled,
                smsRecordingMode = recordingMode?.name,
                smsPreserveEvidence = preserveEvidence
            ).onSuccess {
                _snackbarMessage.value = when {
                    recordingMode != null -> "SMS mode set to ${recordingMode.label}"
                    monitoringEnabled == true -> "SMS auto-tracking enabled"
                    monitoringEnabled == false -> "SMS auto-tracking paused"
                    else -> "SMS preferences updated"
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update SMS preferences"
            }
        }
    }

    fun scanSmsInbox(context: Context, lookbackDays: Int = 30) {
        if (_isSmsScanning.value) return
        if (!SmsInboxReader.hasReadSmsPermission(context)) {
            _snackbarMessage.value = "SMS read permission is required to scan your inbox. You can also paste an SMS manually."
            return
        }
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isSmsScanning.value = true
            try {
                val now = System.currentTimeMillis()
                val sinceMillis = now - lookbackDays.coerceIn(1, 365).toLong() * 86_400_000L
                val readResult = withContext(Dispatchers.IO) {
                    SmsInboxReader.readRecentFinancialSms(appContext, sinceMillis = sinceMillis)
                }
                readResult.onSuccess { messages ->
                    if (messages.isEmpty()) {
                        repository.updateUserSettings(smsLastScanMillis = now)
                        _snackbarMessage.value = "No new financial SMS alerts found in the last $lookbackDays days"
                    } else {
                        processRawSmsMessagesInternal(messages, updateScanTimestamp = true, showSummaryToast = true)
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Unable to read SMS inbox"
                }
            } finally {
                _isSmsScanning.value = false
            }
        }
    }

    fun processIncomingSms(message: RawSmsMessage) {
        val profile = uiState.value.userProfile
        if (profile?.smsMonitoringEnabled != true) return
        viewModelScope.launch {
            processRawSmsMessagesInternal(listOf(message), updateScanTimestamp = true, showSummaryToast = true)
        }
    }

    fun analyzePastedSms(sender: String, body: String) {
        val cleanBody = body.trim()
        if (cleanBody.length < 15) {
            _snackbarMessage.value = "Please paste a complete bank or UPI SMS message"
            return
        }
        if (SmsTransactionEngine.isOtpOrNoise(sender, cleanBody)) {
            _snackbarMessage.value = "Ignored: OTPs, PINs, promotions, and non-transaction messages are filtered out"
            return
        }
        viewModelScope.launch {
            _isSmsScanning.value = true
            try {
                val raw = RawSmsMessage(
                    id = "paste_${System.currentTimeMillis()}",
                    sender = sender.trim().ifBlank { "BANK-SMS" },
                    body = cleanBody,
                    timestampMillis = System.currentTimeMillis()
                )
                processRawSmsMessagesInternal(listOf(raw), updateScanTimestamp = false, showSummaryToast = true)
            } finally {
                _isSmsScanning.value = false
            }
        }
    }

    private suspend fun processRawSmsMessagesInternal(
        messages: List<RawSmsMessage>,
        updateScanTimestamp: Boolean,
        showSummaryToast: Boolean
    ) {
        val snapshot = uiState.value
        val profile = snapshot.userProfile
        val mode = SmsRecordingMode.fromRaw(profile?.smsRecordingMode ?: SmsRecordingMode.REVIEW.name)
        val preserveEvidence = profile?.smsPreserveEvidence == true
        val aiEnabled = profile?.aiAssistantEnabled == true
        val activeCategories = snapshot.effectiveCategories.filter { !it.archived }
        val activeCategoryNamesByGroup = activeCategories.groupBy { it.groupType }
            .mapValues { (_, list) -> list.map { it.name } }

        val mutableCandidates = snapshot.smsCandidates.toMutableList()
        var addedReviewCount = 0
        var autoRecordedCount = 0
        var duplicateCount = 0
        var aiCallsRemaining = 8 // Cap optional AI enrichment per batch for responsiveness

        for (raw in messages) {
            var draft = SmsTransactionEngine.parseSms(
                sender = raw.sender,
                body = raw.body,
                receivedAtMillis = raw.timestampMillis,
                categories = activeCategories,
                rules = snapshot.categoryRules,
                accounts = snapshot.accounts
            ) ?: continue

            val matchedAccount = SmsTransactionEngine.matchAccount(
                maskedDigits = draft.maskedAccountDigits,
                bankName = draft.bankName,
                accounts = snapshot.accounts
            )

            // Skip exact already-ingested fingerprint silently during inbox re-scans
            if (mutableCandidates.any { it.messageFingerprint == draft.messageFingerprint }) {
                continue
            }

            val duplicate = SmsTransactionEngine.detectDuplicate(
                draft = draft,
                matchedAccountId = matchedAccount?.id,
                existingLedger = snapshot.ledger,
                existingCandidates = mutableCandidates
            )

            var aiEnhanced = false
            if (aiEnabled && draft.needsAiEnrichment && duplicate == null && aiCallsRemaining > 0) {
                aiCallsRemaining--
                val groupKey = SmsTransactionEngine.directionForKind(draft.detectedKind)
                val allowedCats = activeCategoryNamesByGroup[groupKey].orEmpty()
                    .ifEmpty { activeCategories.map { it.name } }
                val enriched = aiService.enrichAmbiguousSms(
                    redactedSnippet = draft.redactedPreview,
                    sender = draft.senderAddress,
                    detectedKindLabel = draft.detectedKind.label,
                    availableCategories = allowedCats
                )
                if (enriched != null) {
                    aiEnhanced = true
                    draft = draft.copy(
                        merchantName = enriched.merchantName.ifBlank { draft.merchantName },
                        suggestedCategory = enriched.suggestedCategory,
                        categoryReason = "AI: ${enriched.categoryReason}",
                        confidenceScore = maxOf(draft.confidenceScore, enriched.confidenceScore)
                    )
                }
            }

            val shouldAuto = SmsTransactionEngine.shouldAutoRecord(
                mode = mode,
                draft = draft,
                matchedAccount = matchedAccount,
                duplicate = duplicate
            )

            val status = when {
                duplicate != null -> SmsReviewStatus.DUPLICATE
                shouldAuto -> SmsReviewStatus.AUTO_RECORDED
                else -> SmsReviewStatus.AWAITING_REVIEW
            }

            val res = repository.recordSmsCandidate(
                draft = draft,
                matchedAccount = matchedAccount,
                reviewStatus = status,
                duplicateOfId = duplicate?.existingId,
                duplicateReason = duplicate?.reason,
                aiEnhanced = aiEnhanced,
                preserveEvidence = preserveEvidence,
                autoRecordToLedger = shouldAuto
            )
            res.onSuccess { newId ->
                when (status) {
                    SmsReviewStatus.AUTO_RECORDED -> autoRecordedCount++
                    SmsReviewStatus.DUPLICATE -> duplicateCount++
                    else -> addedReviewCount++
                }
                mutableCandidates += SmsTransactionCandidate(
                    id = newId,
                    userId = currentUserId,
                    messageFingerprint = draft.messageFingerprint,
                    senderAddress = draft.senderAddress,
                    bankName = draft.bankName,
                    maskedAccountDigits = draft.maskedAccountDigits,
                    matchedAccountId = matchedAccount?.id,
                    matchedAccountName = matchedAccount?.name,
                    detectedKind = draft.detectedKind.name,
                    lifecycleStatus = draft.lifecycleStatus.name,
                    amountPaise = draft.amountPaise,
                    merchantName = draft.merchantName,
                    paymentMethod = draft.paymentMethod.name,
                    referenceId = draft.referenceId,
                    transactionDateMillis = draft.transactionDateMillis,
                    suggestedCategory = draft.suggestedCategory,
                    reviewStatus = status.name
                )
            }
        }

        if (updateScanTimestamp) {
            repository.updateUserSettings(smsLastScanMillis = System.currentTimeMillis())
        }

        if (showSummaryToast) {
            val parts = buildList {
                if (autoRecordedCount > 0) add("$autoRecordedCount auto-recorded")
                if (addedReviewCount > 0) add("$addedReviewCount awaiting review")
                if (duplicateCount > 0) add("$duplicateCount duplicate(s) flagged")
            }
            _snackbarMessage.value = if (parts.isEmpty()) {
                "All scanned financial SMS alerts are already up to date"
            } else {
                "SMS scan complete: ${parts.joinToString(" · ")}"
            }
        }
    }

    fun approveSmsCandidate(
        candidate: SmsTransactionCandidate,
        finalAmountPaise: Long,
        finalKind: SmsDetectedKind,
        finalCategory: String,
        finalSubcategory: String?,
        finalMerchant: String,
        finalDescription: String,
        finalDateMillis: Long,
        finalAccount: FinancialAccount?,
        destinationAccount: FinancialAccount? = null,
        saveRuleForMerchant: Boolean = false,
        linkedLoanId: String? = null,
        linkedInvestmentAssetId: String? = null,
        linkedRepaymentLendingId: String? = null,
        linkedBorrowerIdForLending: String? = null,
        linkedRefundTxId: String? = null
    ) {
        val snapshot = uiState.value
        val direction = SmsTransactionEngine.directionForKind(finalKind)
        val cleanKw = finalMerchant.trim().lowercase()
        val existingRule = snapshot.categoryRules.firstOrNull {
            it.keyword.equals(cleanKw, ignoreCase = true) && it.txDirection == direction
        }
        val linkedLoanVal = linkedLoanId?.let { id -> snapshot.loanValuations.firstOrNull { it.loan.id == id } }
        val linkedAsset = linkedInvestmentAssetId?.let { id -> snapshot.accounts.firstOrNull { it.id == id } }
        val linkedRepaymentLending = linkedRepaymentLendingId?.let { id ->
            snapshot.lendingValuations.firstOrNull { it.record.id == id }
        }
        val linkedBorrower = linkedBorrowerIdForLending?.let { id ->
            snapshot.borrowers.firstOrNull { it.id == id }
        }
        val linkedRefundTx = linkedRefundTxId?.let { id ->
            snapshot.ledger.firstOrNull { it.id == id }
        }
        viewModelScope.launch {
            repository.approveSmsCandidate(
                candidate = candidate,
                finalAmountPaise = finalAmountPaise,
                finalKind = finalKind,
                finalCategory = finalCategory,
                finalSubcategory = finalSubcategory,
                finalMerchant = finalMerchant,
                finalDescription = finalDescription,
                finalDateMillis = finalDateMillis,
                finalAccount = finalAccount,
                destinationAccount = destinationAccount,
                saveRuleForMerchant = saveRuleForMerchant,
                existingRuleId = existingRule?.id,
                existingRuleMatchCount = existingRule?.matchCount ?: 0L,
                linkedLoanValuation = linkedLoanVal,
                linkedInvestmentAsset = linkedAsset,
                linkedRepaymentLending = linkedRepaymentLending,
                linkedBorrowerForLending = linkedBorrower,
                linkedRefundForTx = linkedRefundTx
            ).onSuccess {
                _snackbarMessage.value = when {
                    linkedLoanVal != null -> "Saved & linked to ${linkedLoanVal.loan.loanName}"
                    linkedAsset != null -> "Saved & added to ${linkedAsset.name}"
                    linkedRepaymentLending != null -> "Saved & recorded repayment from ${linkedRepaymentLending.record.borrowerName}"
                    linkedBorrower != null -> "Saved & recorded money lent to ${linkedBorrower.name}"
                    linkedRefundTx != null -> "Refund saved & linked to original purchase"
                    saveRuleForMerchant -> "Transaction saved & rule learned for \"$finalMerchant\""
                    else -> "Transaction approved and saved"
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to approve SMS transaction"
            }
        }
    }

    fun ignoreSmsCandidate(candidateId: String, markAsDuplicate: Boolean = false) {
        viewModelScope.launch {
            repository.markSmsCandidateIgnored(candidateId, markAsDuplicate)
                .onSuccess {
                    _snackbarMessage.value = if (markAsDuplicate) "Marked as duplicate" else "SMS transaction ignored"
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Update failed"
                }
        }
    }

    fun clearSmsCandidates(includeApproved: Boolean = false) {
        val targets = uiState.value.smsCandidates.filter { cand ->
            includeApproved || cand.reviewStatus == SmsReviewStatus.IGNORED.name || cand.reviewStatus == SmsReviewStatus.DUPLICATE.name
        }.map { it.id }
        if (targets.isEmpty()) {
            _snackbarMessage.value = "Nothing to clear"
            return
        }
        viewModelScope.launch {
            repository.clearSmsCandidates(targets)
                .onSuccess { count -> _snackbarMessage.value = "Cleared $count SMS item(s)" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Clear failed" }
        }
    }

    fun saveCategory(
        existingId: String?,
        name: String,
        groupType: CategoryGroupType,
        iconKey: String,
        colorHex: String,
        subcategories: List<String>,
        isDefault: Boolean = false,
        archived: Boolean = false,
        sortOrder: Long = 50L
    ) {
        viewModelScope.launch {
            repository.saveCategory(
                existingId = existingId,
                name = name,
                groupType = groupType,
                iconKey = iconKey,
                colorHex = colorHex,
                subcategories = subcategories,
                isDefault = isDefault,
                archived = archived,
                sortOrder = sortOrder
            ).onSuccess {
                _snackbarMessage.value = if (archived) "Category archived" else "Category \"$name\" saved"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save category"
            }
        }
    }

    fun deleteCategory(category: FinanceCategory) {
        viewModelScope.launch {
            if (category.isDefault) {
                // Default categories are archived cleanly rather than breaking references
                repository.saveCategory(
                    existingId = category.id,
                    name = category.name,
                    groupType = CategoryGroupType.fromRaw(category.groupType),
                    iconKey = category.iconKey,
                    colorHex = category.colorHex,
                    subcategories = category.subcategories,
                    isDefault = true,
                    archived = !category.archived,
                    sortOrder = category.sortOrder
                ).onSuccess {
                    _snackbarMessage.value = if (category.archived) "Category restored" else "Category archived"
                }.onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Action failed"
                }
            } else {
                repository.deleteCategory(category.id)
                    .onSuccess { _snackbarMessage.value = "Custom category deleted" }
                    .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed" }
            }
        }
    }

    fun saveCategoryRuleDetailed(
        keyword: String,
        category: String,
        txDirection: String,
        subcategory: String? = null,
        matchField: String = "MERCHANT",
        ruleSource: String = "USER"
    ) {
        val cleanKw = keyword.trim().lowercase()
        val existing = uiState.value.categoryRules.firstOrNull {
            it.keyword.equals(cleanKw, ignoreCase = true) && it.txDirection == txDirection
        }
        viewModelScope.launch {
            repository.saveCategoryRule(
                keyword = cleanKw,
                category = category,
                txDirection = txDirection,
                existingRuleId = existing?.id,
                existingMatchCount = existing?.matchCount ?: 0L,
                subcategory = subcategory,
                matchField = matchField,
                ruleSource = ruleSource
            ).onSuccess {
                _snackbarMessage.value = "Rule saved: \"$cleanKw\" → $category"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not save rule"
            }
        }
    }

    fun acceptSuggestedCategoryRule(suggestion: SuggestedCategoryRule) {
        saveCategoryRuleDetailed(
            keyword = suggestion.merchantKeyword,
            category = suggestion.suggestedCategory,
            txDirection = suggestion.txDirection,
            subcategory = suggestion.suggestedSubcategory,
            matchField = "MERCHANT",
            ruleSource = "AI_SUGGESTED"
        )
    }

    private companion object {
        const val TAG = "FinanceVM"
    }
}
